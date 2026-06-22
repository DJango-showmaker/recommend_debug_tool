package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.config.BlacklistDictManager;
import com.jd.gie.framework.common.config.context.ContextHolder;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.spring.SpringUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.CollectionUtils;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 黑名单动态获取及按需拼装算子
 *
 * @author antigravity
 */
@Slf4j
@Data
public class BlacklistFetchProcessor extends FlowProcessor {

    private List<String> blacklistKeys;

    private BlacklistDictManager blackDictManager;

    public void setBlacklistDictManagerForTest(BlacklistDictManager dictManager) {
        this.blackDictManager = dictManager;
    }

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getAnonymousEmit(0).declareType(ProcessContext.class);
        return true;
    }

    @Override
    protected ProcessorType getProcessorType() {
        return ProcessorType.CONTEXT;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        // 获取配置中需要的黑名单 Key 列表
        Object keysObj = processorConfig.get("blacklistKeys");
        if (keysObj instanceof List) {
            blacklistKeys = (List<String>) keysObj;
        }
        else if (keysObj instanceof String) {
            blacklistKeys = Arrays.stream(((String) keysObj).split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(java.util.stream.Collectors.toList());
        }
        return blacklistKeys;
    }

    @Override
    protected int doProcess() {
        ProcessContext processContext = vertex.getAnonymousDependency(0).getTarget().getValue(ProcessContext.class);

        if (CollectionUtils.isEmpty(blacklistKeys)) {
            LogUtil.info("blacklistKeys is empty, skip fetching blacklist data.");
            return emitOutputData(processContext, 0, ProcessContext.class, 1);
        }

        BlacklistDictManager dictManager = this.blackDictManager;
        if (dictManager == null) {
            try {
                dictManager = SpringUtils.getBean(BlacklistDictManager.class);
            }
            catch (Exception e) {
                LogUtil.error("Failed to get BlacklistDictManager bean from spring context", e);
            }
        }

        if (dictManager == null) {
            LogUtil.error("BlacklistDictManager is null, cannot fetch blacklist data.");
            return emitOutputData(processContext, 0, ProcessContext.class, 1);
        }

        Map<String, Map<String, Set<String>>> multiDimFilters = getOrCreateMultiDimFilters(processContext);

        for (String blacklistKey : blacklistKeys) {
            if (blacklistKey == null || blacklistKey.trim().isEmpty()) {
                continue;
            }
            blacklistKey = blacklistKey.trim();
            // live_entry_recall_filter_sensitive_cid3
            Set<String> blacklistSet = dictManager.getBlacklist(blacklistKey);
            String dim = dictManager.getBlacklistDim(blacklistKey);

            if (dim == null || dim.trim().isEmpty()) {
                LogUtil.warn("blacklistKey: {} has no associated dimension, skip. meta={}", blacklistKey,
                        dictManager.getMeta(blacklistKey));
                continue;
            }

            if (CollectionUtils.isEmpty(blacklistSet)) {
                LogUtil.info("blacklistKey: {} has empty values, dim={}.", blacklistKey, dim);
                // 即使为空也写入，以便覆盖或者保持结构
                Map<String, Set<String>> dimFilters = multiDimFilters.computeIfAbsent(dim,
                        k -> new ConcurrentHashMap<>());
                dimFilters.put(blacklistKey, Collections.emptySet());
                continue;
            }

            Map<String, Set<String>> dimFilters = multiDimFilters.computeIfAbsent(dim, k -> new ConcurrentHashMap<>());
            dimFilters.put(blacklistKey, blacklistSet);
            LogUtil.info("Successfully fetched blacklist Key: {}, dim={}, size={}", blacklistKey, dim,
                    blacklistSet.size());
        }

        return emitOutputData(processContext, 0, ProcessContext.class, 1);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Map<String, Set<String>>> getOrCreateMultiDimFilters(ProcessContext processContext) {
        Map<String, ContextHolder<Object>> contextHolderMap = processContext.getContextData();
        ContextHolder<Object> holder = contextHolderMap.get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY);
        if (holder != null && holder.getValue() instanceof Map) {
            return (Map<String, Map<String, Set<String>>>) holder.getValue();
        }
        Map<String, Map<String, Set<String>>> multiDimFilters = new ConcurrentHashMap<>();
        processContext.addContextData(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY, multiDimFilters);
        return multiDimFilters;
    }

}
