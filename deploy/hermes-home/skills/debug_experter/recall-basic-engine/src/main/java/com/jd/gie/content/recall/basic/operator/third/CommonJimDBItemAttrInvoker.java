package com.jd.gie.content.recall.basic.operator.third;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.data.JimDBValuePatternFormat;
import com.jd.gie.content.recall.basic.model.data.MultiSourceItemAttrConfig;
import com.jd.gie.content.recall.basic.operator.third.es.BasicRecallDataSourceFactory;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.framework.common.config.operators.JimDbConfig;
import com.jd.gie.framework.common.mertrics.MertricHolder;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.*;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.jim.cli.Cluster;
import com.jd.jim.cli.exception.JimException;
import com.jd.jsf.gd.error.ClientTimeoutException;
import com.jd.jsf.gd.error.RpcException;
import com.jd.ninen.repo.jimdbDataTool.util.CompletableFutureExpandUtils;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Data
@Slf4j
public class CommonJimDBItemAttrInvoker extends CommonUADSItemAttrInvoker {

    protected static final String jimdbRequestUmpKey = "recall.basic.item.attr.jimdb.get";

    protected Cluster service;

    private String dataSource;

    private JimDBValuePatternFormat jimDBValuePatternFormat;

    public CommonJimDBItemAttrInvoker() {
        super();
    }

    public CommonJimDBItemAttrInvoker(String source) {
        super(source);
        dataSource = source;
    }

    @Override
    public void buildParam() {
        jimDBValuePatternFormat = JimUtils
            .parseValuePattern(recallConfig.getMultiSourceItemAttrConfig().getJimDBSourceConfig().getJimValuePattern());
        if (jimDBValuePatternFormat != null) {
            // 明确不需要多行数据
            jimDBValuePatternFormat.setRowSep(null);
        }
        else {
            LogUtil.warn("jimDBValuePatternFormat is null, check jimKeyPattern config, dataSource:{}", dataSource);
        }
    }

    @NotNull
    private List<String> buildItemJimKeys(List<Long> idList) {
        if (recallConfig == null || itemFeatureListConfig == null) {
            throw new RuntimeException("item attr config is null");
        }

        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(doRequestItemCountUmpKey + "." + itemTypeStr),
                ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()));
        watcher.closeWithElapsedTime(idList.size(), TimeUnit.MILLISECONDS);
        watcher.close();

        MultiSourceItemAttrConfig.JimDBSourceConfig sourceConfig = recallConfig.getMultiSourceItemAttrConfig()
            .getJimDBSourceConfig();
        if (sourceConfig == null) {
            LogUtil.warn("lack item attr jimdb source config");
            return Collections.emptyList();
        }
        return Opt16.ofBlankAble(sourceConfig.getJimKeyPattern()).stream().flatMap(s -> {
            List<Object> replaceIndex = StringUtils.findReplaceIndex(s);
            return idList.stream()
                .map(r -> StringFormatUtils.simpleFormat(sourceConfig.getJimKeyPattern(), replaceIndex, r,
                        RequestUtils.getRequestContext()));
        }).distinct().collect(Collectors.toList());
    }

    @Override
    public Opt16<Map<Long, Map<String, Object>>> invoke(List<List<Long>> itemIdsList) {
        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MertricHolder callerInfo = MertricProvider
            .registerInfo(RecallMonitorUtils.getEnvUmpKey(allRequestUmpKey + "." + itemTypeStr));
        try {
            return getAllItemAttrResult(itemIdsList);
        }
        catch (Exception e) {
            LogUtil.warn("get all item attr result error", e);
            MertricProvider.scopeFunctionError(callerInfo);
        }
        finally {
            MertricProvider.scopeEnd(callerInfo);
        }
        return Opt16.empty();
    }

    protected Opt16<Map<Long, Map<String, Object>>> getAllItemAttrResult(List<List<Long>> itemIdsList) {
        if (itemFeatureListConfig.getCacheConfig() != null) {
            CommonCacheWrapper<Long, Map<String, Object>> cache = CommonCacheFactory.getInstance()
                .getCache(itemFeatureListConfig.getCacheConfig());
            if (null == cache) {
                return batchGetItemAttrResult(itemIdsList);
            }
            else {
                List<Long> itemIds = itemIdsList.stream().flatMap(Collection::stream).collect(Collectors.toList());
                List<Integer> reqCacheStats = new ArrayList<>();
                reqCacheStats.add(itemIds.size());
                List<Long> noCacheKeysWrapper = new ArrayList<>();
                Map<Long, Map<String, Object>> valueMap = cache.getAll(itemIds, noKeys -> {
                    List<Long> currentNoCacheKeys = Lists.newArrayList(noKeys);
                    noCacheKeysWrapper.addAll(currentNoCacheKeys);
                    List<List<Long>> tempIdsList = new ArrayList<>(CollUtil.split(currentNoCacheKeys,
                            Opt16.ofNullable(recallConfig.getBatchSize()).filter(t -> t > 0).orElse(defaultBatchSize)));
                    LogUtil.debug("{} no cache keys:{} batch {}", itemFeatureListConfig.getItemType().name(),
                            currentNoCacheKeys.size(), tempIdsList.size());
                    return batchGetItemAttrResult(tempIdsList).orElse(Collections.emptyMap());
                });
                reqCacheStats.add(noCacheKeysWrapper.size());
                long size = cache.estimatedSize();
                reqCacheStats.add(Math.toIntExact(size));
                LogUtil.debug("{} cached key count:{}", itemFeatureListConfig.getItemType().name(),
                        itemIds.stream().filter(x -> !noCacheKeysWrapper.contains(x)).count());
                LogUtil.debug("{} query key count:{}", itemFeatureListConfig.getItemType().name(),
                        noCacheKeysWrapper.size());
                String itemTypeStr = itemFeatureListConfig.getItemType().name();
                MonitorUtils.reportCacheHit(reqCacheStats, cacheHitUmpKey + "." + itemTypeStr,
                        cacheSizeUmpKey + "." + itemTypeStr);
                return Opt16.ofNullable(valueMap);
            }
        }
        else {
            return batchGetItemAttrResult(itemIdsList);
        }
    }

    public Opt16<Map<Long, Map<String, Object>>> batchGetItemAttrResult(List<List<Long>> itemIdsList) {
        int timeout = Opt16.ofNullable(recallConfig.getTimeout()).orElse(defaultTimeout);
        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MertricHolder callerInfo = MertricProvider.registerInfo(
                RecallMonitorUtils.getEnvUmpKey(batchRequestUmpKey + "." + itemTypeStr), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        List<CompletableFuture<Map<Long, Map<String, Object>>>> itemAttrRespList = itemIdsList.stream()
            .map(itemIds -> CompletableFuture.supplyAsync(() -> getSourceItemAttrResult(itemIds), executor))
            .map(cf -> CompletableFutureExpandUtils.orTimeout(cf, timeout, TimeUnit.MILLISECONDS))
            .collect(Collectors.toList());
        try {
            CompletableFuture.allOf(itemAttrRespList.toArray(new CompletableFuture[] {}))
                .get(timeout, TimeUnit.MILLISECONDS);
        }
        catch (Exception e) {
            MertricProvider.scopeFunctionError(callerInfo);
            if (e instanceof TimeoutException) {
                LogUtil.warn("{} {} batch task error, timeout={}, {}", ContextUtils.getNodeId(),
                        ContextUtils.getGraphId(), timeout, e.getMessage());
            }
            else {
                LogUtil.warn("{} {} batch task error", ContextUtils.getNodeId(), ContextUtils.getGraphId(), e);
            }
        }
        finally {
            MertricProvider.scopeEnd(callerInfo);
        }
        return Opt16.ofNullable(itemAttrRespList.stream().map(cf -> {
            if (cf == null) {
                return null;
            }
            try {
                return cf.get();
            }
            catch (Exception e) {
                LogUtil.warn("{} {} get item service result error", ContextUtils.getNodeId(), ContextUtils.getGraphId(),
                        e);
                return null;
            }
        })
            .filter(Objects::nonNull)
            .flatMap(map -> map.entrySet().stream())
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (existing, replacement) -> replacement)));
    }

    @Override
    protected Map<Long, Map<String, Object>> getSourceItemAttrResult(List<Long> itemIds) {
        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MertricHolder oneCallerInfo = MertricProvider
            .registerInfo(RecallMonitorUtils.getEnvUmpKey(requestUmpKey + "." + itemTypeStr));
        try {
            return getItemAttrResult(itemIds);
        }
        catch (Exception e) {
            String requestId = ContextUtils.getRequestId();
            LogUtil.warn("{} get item attr result error {} {} ", requestId, ContextUtils.getNodeId(),
                    ContextUtils.getGraphId(), e);
            MertricProvider.scopeFunctionError(oneCallerInfo);
        }
        finally {
            MertricProvider.scopeEnd(oneCallerInfo);
        }
        return Maps.newHashMap();
    }

    private Map<Long, String> doRequest(List<Long> itemIds, List<String> jimKeys) {
        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(doRequestUmpKey + "." + itemTypeStr), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        Map<Long, String> response;
        try {
            List<String> jimResult = mGet(jimKeys.toArray(new String[] {}));
            response = IntStream.range(0, itemIds.size()).boxed().collect(Collectors.toMap(itemIds::get, t -> {
                if (jimResult.get(t) == null) {
                    return "";
                }
                else {
                    return jimResult.get(t);
                }
            }));
        }
        catch (Exception e) {
            MertricProvider.faultWatcher(watcher);
            if (e instanceof RpcException) {
                if (e.getCause() instanceof ClientTimeoutException) {
                    TrivialLogUtil.warn("调用JimDB Item Attr超时 e:{}, nodeId:{}", ExceptionUtil.stacktraceToString(e),
                            ContextUtils.getNodeId());
                }
            }
            LogUtil.warn("调用JimDB Item Attr失败, {} {} 参数:{}", ContextUtils.getNodeId(), ContextUtils.getGraphId(),
                    itemIds, e);
            return null;
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
        return response;
    }

    private List<String> mGet(String[] r) {
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(RecallMonitorUtils.getEnvUmpKey(jimdbRequestUmpKey),
                ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()),
                MetricTag.of("dataSource", dataSource));
        try {
            return getService().mGet(r);
        }
        catch (Exception e) {
            MertricProvider.faultWatcher(watcher);
            if (e instanceof JimException && (e.toString().toLowerCase().contains("timeout")
                    || e.toString().toLowerCase().contains("interrupted"))) {
                TrivialLogUtil.warn("{} {} read jimdb {} timeout", ContextUtils.getNodeId(), ContextUtils.getGraphId(),
                        dataSource);
                return Optional.ofNullable(r)
                    .map(lengthArray -> IntStream.range(0, lengthArray.length)
                        .mapToObj(index -> (String) null)
                        .collect(Collectors.toList()))
                    .orElse(Collections.emptyList());
            }
            else {
                throw e;
            }
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
    }

    @Override
    protected Map<Long, Map<String, Object>> getItemAttrResult(List<Long> itemIds) {
        List<String> jimKeys = buildItemJimKeys(itemIds);
        Map<Long, String> response = doRequest(itemIds, jimKeys);
        if (response == null) {
            LogUtil.warn("jimdb item attr result empty {}", itemIds);
            return Maps.newHashMap();
        }
        Map<Long, Map<String, Object>> attrResult = new HashMap<>(itemIds.size());
        parseJimAttrResult(response, attrResult);
        return attrResult;
    }

    private void parseJimAttrResult(Map<Long, String> response, Map<Long, Map<String, Object>> attrResult) {
        response.forEach((itemId, str) -> {
            if (str == null || str.isEmpty()) {
                attrResult.put(itemId, Collections.emptyMap());
            }
            else {
                SimpleDoc doc = parseOneJimValue(str);
                if (doc != null) {
                    Map<String, Object> mergedData = new HashMap<>(
                            (doc.getInnerData() == null ? 0 : doc.getInnerData().size())
                                    + (doc.getExtData() == null ? 0 : doc.getExtData().size()));
                    if (doc.getInnerData() != null) {
                        doc.getInnerData().forEach((key, value) -> {
                            if (key != null && value != null) {
                                mergedData.put(key.getName(), value);
                            }
                        });
                    }
                    if (doc.getExtData() != null) {
                        mergedData.putAll(doc.getExtData());
                    }
                    attrResult.put(itemId, mergedData);
                }
            }
        });
    }

    private SimpleDoc parseOneJimValue(String str) {
        try {
            if (str == null || str.isEmpty()) {
                return null;
            }
            if (jimDBValuePatternFormat.getRowSep() != null) {
                LogUtil.warn("jimdb item attr value pattern format rowSep is not null, {} {} {}",
                        jimDBValuePatternFormat.getRowSep(), ContextUtils.getNodeId(), ContextUtils.getGraphId());
                return null;
            }
            else {
                return SimpleDoc.fromGeneralStr(str, jimDBValuePatternFormat, true);
            }
        }
        catch (Exception e) {
            LogUtil.warn("parse jim value error, {}", str);
        }
        return null;
    }

    @Override
    public Opt16<Map<Long, Map<String, Object>>> doInvoke() {
        Opt16<JimDbConfig> configOpt = JsonUtils.getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(),
                dataSource, JimDbConfig.class);
        if (configOpt.isPresent()) {
            service = configOpt
                .map(config -> BasicRecallDataSourceFactory
                    .<Cluster>getDataSourceClient(BasicRecallDataSourceType.JIMDB, config))
                .orElseThrow(RuntimeException::new, "构建jimdb client失败, dataSource:" + dataSource);
        }
        else {
            LogUtil.error("Failed to get jimdb config, dataSource:{}", dataSource);
        }
        return doBizInvoke();
    }

    protected Opt16<Map<Long, Map<String, Object>>> doBizInvoke() {
        List<List<Long>> req = requestParse();
        if (preInvoke != null && !preInvoke.apply(req)) {
            return Opt16.empty();
        }
        Opt16<Map<Long, Map<String, Object>>> optRes;
        Opt16<Map<Long, Map<String, Object>>> optResult = Opt16.empty();
        try {
            optRes = invoke(req);
            if (postInvoke != null && !postInvoke.apply(optRes)) {
                return Opt16.empty();
            }
            optResult = responseParse(optRes);
        }
        catch (Exception e) {
            LogUtil.error("doBizInvoke error {} {} {}", ContextUtils.getNodeId(), ContextUtils.getGraphId(),
                    ContextUtils.getRequestId(), e);
        }
        return optResult;
    }

}
