package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.util.StrUtil;
import com.jd.fastjson.JSON;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.data.JimDBValuePatternFormat;
import com.jd.gie.content.recall.basic.model.data.SimpleJimDBSourceConfig;
import com.jd.gie.content.recall.basic.operator.third.CommonJimDBInvoker;
import com.jd.gie.content.recall.basic.operator.third.es.BasicRecallDataSourceFactory;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.config.context.ContextHolder;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.operators.JimDbConfig;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.StringUtils;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.jim.cli.Cluster;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.*;

@Slf4j
public class CommonExposureJimDBFetchProcessor extends DefaultGeneralTriggerProcessor {

    private long filterTS;

    private String contextKey;

    private String dim;

    private boolean enableContextKeyPvLog = true;

    private SimpleJimDBSourceConfig authorExpandConfig;

    private Map<String, Object> authorHighQualitySetting;

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        long contentFilterGap = NumberUtils
            .parseNumber(String.valueOf(processorConfig.getOrDefault("filter_latest_gap", "-1")), Long.class);
        filterTS = -1;
        if (contentFilterGap > 0) {
            filterTS = System.currentTimeMillis() - contentFilterGap;
        }
        contextKey = (String) processorConfig.get("expo_ctx_key");
        dim = (String) processorConfig.get("dim");
        enableContextKeyPvLog = "true".equals(processorConfig.getOrDefault("enable_context_key_pv_log", "true"));
        Object authorExpandConfigObj = processorConfig.get("author_expand_config");
        if (authorExpandConfigObj != null) {
            authorExpandConfig = JSON.parseObject(JSON.toJSONString(authorExpandConfigObj),
                    SimpleJimDBSourceConfig.class);
        }
        authorHighQualitySetting = (Map<String, Object>) processorConfig.get("author_high_quality_setting");
        return recallConfig;
    }

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getAnonymousEmit(0).declareType(ProcessContext.class);
        return true;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);

        CommonJimDBInvoker invoker = new CommonJimDBInvoker(getRecallConfig().getDataSource(processContext),
                buildInvokerParam(processContext));
        invoker.setType(getRecallConfig().getType());
        invoker.setTimeout(getRecallConfig().getTimeout());
        invoker.setLogSearchKey(getProcessorType());
        if (getRecallConfig().getBatchSize() != null && getRecallConfig().getBatchSize() > 0) {
            invoker.setBatchSize(getRecallConfig().getBatchSize());
        }
        invoker.setBizId(processContext.getBizId());
        MatchDocs<SimpleDoc> result = invoker.doInvoke().orElse(MatchDocs.EMPTY_DOCS);
        LogUtil.info("recall count:{}", result.getData().size());

        Set<String> expoSet;
        if (authorExpandConfig != null) {
            MatchDocs<SimpleDoc> authorAttr = getAuthorExpandData(authorExpandConfig, processContext);
            Map<String, String> authorLevelMap;
            if (authorAttr != null && !authorAttr.getData().isEmpty()) {
                authorLevelMap = authorAttr.getData()
                    .stream()
                    .collect(Collectors.toMap(x -> x.<String>getFieldValue(brAuthorId),
                            x -> x.<String>getFieldValue(brAuthorId), (a, b) -> a));
            }
            else {
                authorLevelMap = Collections.emptyMap();
            }
            long curTime = System.currentTimeMillis();
            Map<String, Long> levelExpoExpireTSMap = ((Map<String, Object>) authorHighQualitySetting.get("live"))
                .entrySet()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, x -> {
                    long gap = (Long) x.getValue();
                    return curTime - gap * 1000;
                }));
            long defaultExpoGapMS = levelExpoExpireTSMap.get("-1");
            expoSet = result.getData().stream().map(x -> {
                String authorId = x.getFieldValue(brAuthorId);
                String contentId = x.getFieldValue(brItemId);
                long expoTs = x.<Long>getFieldValue(brExpoTimeStamp);
                String level = authorLevelMap.get(authorId);
                if (level != null) {
                    return expoTs > levelExpoExpireTSMap.getOrDefault(level, defaultExpoGapMS) ? contentId : null;
                }
                else {
                    return expoTs > defaultExpoGapMS ? contentId : null;
                }
            }).filter(Objects::nonNull).collect(Collectors.toSet());
        }
        else {
            if (filterTS > 0) {
                expoSet = result.getData().stream().filter(x -> {
                    Long ts = x.getFieldValue(brExpoTimeStamp);
                    return ts == null || ts > filterTS;
                }).map(t -> getDimValue(t, dim)).filter(Objects::nonNull).collect(Collectors.toSet());
            }
            else {
                expoSet = result.getData()
                    .stream()
                    .map(t -> getDimValue(t, dim))
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            }
        }

        if (contextKey != null && StrUtil.isNotEmpty(dim)) {
            Map<String, ContextHolder<Object>> contextHolderMap = processContext.getContextData();
            Map<String, Map<String, Set<String>>> multiDimFilters;
            if (contextHolderMap.containsKey(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)) {
                multiDimFilters = (Map<String, Map<String, Set<String>>>) contextHolderMap
                    .get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)
                    .getValue();
                if (multiDimFilters == null) {
                    multiDimFilters = new ConcurrentHashMap<>();
                    processContext.addContextData(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY, multiDimFilters);
                }
            }
            else {
                multiDimFilters = new ConcurrentHashMap<>();
                processContext.addContextData(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY, multiDimFilters);
            }
            Map<String, Set<String>> dimFilters = multiDimFilters.computeIfAbsent(dim, k -> new ConcurrentHashMap<>());
            dimFilters.put(contextKey, expoSet);
            processContext.addContextData(contextKey, expoSet);
            LogUtil.info("{}:{}", contextKey, expoSet);
            if (enableContextKeyPvLog) {
                PVLogInfoUtils.log(contextKey, expoSet);
            }
        }
        return emitOutputData(processContext, 0, ProcessContext.class, 1);
    }

    private String getDimValue(SimpleDoc doc, String dim) {
        if (dim.equals("content")) {
            return doc.getFieldValue(brItemId);
        }
        else if (dim.equals("author")) {
            return doc.getFieldValue(brAuthorId);
        }
        else if (dim.equals("sku")) {
            return doc.getFieldValue(brItemId);
        }
        else {
            LogUtil.warn("not support dim:{}", dim);
        }
        return null;
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.CONTEXT;
    }

    public MatchDocs<SimpleDoc> getAuthorExpandData(SimpleJimDBSourceConfig authorExpandConfig,
            ProcessContext processContext) {
        if (authorExpandConfig.getDataSource() == null) {
            return null;
        }
        JimDBValuePatternFormat jimDBValuePatternFormat = JimUtils.parseValuePattern(
                getRecallConfig().getMultiSourceItemAttrConfig().getJimDBSourceConfig().getJimValuePattern());

        List<String> queryKeys = Opt16.ofBlankAble(authorExpandConfig.getJimKeyPattern()).stream().map(s -> {
            List<Object> replaceIndex = StringUtils.findReplaceIndex(s);
            return StringFormatUtils.simpleFormat(authorExpandConfig.getJimKeyPattern(), replaceIndex, null,
                    RequestUtils.getRequestContext());
        }).collect(Collectors.toList());
        if (queryKeys.isEmpty()) {
            return null;
        }

        Opt16<JimDbConfig> configOpt = JsonUtils.getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(),
                authorExpandConfig.getDataSource(), JimDbConfig.class);
        Cluster service;
        if (configOpt.isPresent()) {
            service = configOpt
                .map(config -> BasicRecallDataSourceFactory
                    .<Cluster>getDataSourceClient(BasicRecallDataSourceType.JIMDB, config))
                .orElseThrow(RuntimeException::new,
                        "构建jimdb client失败, dataSource:" + authorExpandConfig.getDataSource());
        }
        else {
            LogUtil.error("Failed to get jimdb config, dataSource:{}", authorExpandConfig.getDataSource());
            return null;
        }

        try {
            Map<String, String> cachedMap = LocalCacheHelper.AUTHOR_ATTR_CACHE.getAllPresent(queryKeys);

            List<String> missedKeys = queryKeys.stream()
                .filter(k -> !cachedMap.containsKey(k))
                .collect(Collectors.toList());

            if (!missedKeys.isEmpty()) {
                List<String> jimdbResult = service.mGet(missedKeys.toArray(new String[0]));
                for (int i = 0; i < missedKeys.size(); i++) {
                    String value = jimdbResult.get(i);
                    if (value != null) {
                        cachedMap.put(missedKeys.get(i), value);
                        LocalCacheHelper.AUTHOR_ATTR_CACHE.put(missedKeys.get(i), value);
                    }
                }
            }

            List<String> result = queryKeys.stream().map(cachedMap::get).collect(Collectors.toList());
            return MatchDocs.toMatchDocs(result.stream()
                .filter(Objects::nonNull)
                .map(x -> SimpleDoc.fromGeneralStrMultiRow(x, jimDBValuePatternFormat, true))
                .filter(Objects::nonNull)
                .flatMap(Collection::stream)
                .collect(Collectors.toList()));
        }
        catch (Exception e) {
            LogUtil.error("Failed to get author expand data, dataSource:{}", authorExpandConfig.getDataSource(), e);
        }
        return null;
    }

}