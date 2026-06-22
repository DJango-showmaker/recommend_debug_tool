package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.util.NumberUtil;
import com.alibaba.fastjson2.JSON;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.AbstractJsfInvoker;
import com.jd.gie.content.recall.basic.operator.third.TriggerType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RecallExposureConfig;
import com.jd.gie.framework.common.cache.CacheManager;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.enums.Type;
import com.jd.gie.framework.common.util.Opt16;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Slf4j
@Data
public abstract class AbstractJsfRecallProcessor<T, R> extends FlowProcessor {

    @Override
    public int config(Object originOption, Consumer<Object> option) {
        return super.config(originOption, option);
    }

    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        if (vertex.getAnonymousEmitSize() > 0) {
            vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        }
        else {
            vertex.getNamedEmit(0).declareType(MaterialItems.class);
        }
        return true;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        recallConfig.setOptionConfigKey(option());
        recallConfig.setDataSourceParamName(
                (String) processorConfig.getOrDefault(ConstantsConfig.DATA_SOURCE_PARAM_NAME, null));
        recallConfig.setDataSource((String) processorConfig.getOrDefault(ConstantsConfig.DATA_SOURCE, null));
        recallConfig.setType(Type
            .getValue(NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TYPE, "0")))));
        recallConfig.setTimeout(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TIMEOUT, "0"))));

        recallConfig
            .setRecallFilterByContent((Boolean) processorConfig.getOrDefault(ConstantsConfig.FILTER_DIM_CONTENT, true));
        recallConfig
            .setRecallFilterByAuthor((Boolean) processorConfig.getOrDefault(ConstantsConfig.FILTER_DIM_AUTHOR, false));
        recallConfig.setRecallFilterBySku((Boolean) processorConfig.getOrDefault(ConstantsConfig.FILTER_DIM_SKU, true));
        recallConfig.setRecallFilterExtFields(
                (Map<String, String>) processorConfig.getOrDefault(ConstantsConfig.FILTER_DIM_EXT_FIELDS, null));

        recallConfig.setRecallExposureConfig(
                JSON.parseObject(JSON.toJSONString(processorConfig.get(ConstantsConfig.RECALL_EXPOSURE_CONFIG)),
                        RecallExposureConfig.class));

        recallConfig.setRowConfig((Map<String, Object>) processorConfig.getOrDefault(ConstantsConfig.ROW_CONFIG, null));
        recallConfig.setPoolIdKey((String) processorConfig.getOrDefault(ConstantsConfig.POOL_ID_KEY, null));
        recallConfig
            .setExtraFields(Opt16.ofNullable((List<String>) processorConfig.get(ConstantsConfig.RECALL_EXTRA_FIELDS))
                .map(HashSet::new)
                .orElse(null));
        recallConfig
            .setNeedDupExtData((Boolean) processorConfig.getOrDefault(ConstantsConfig.NEED_DUP_EXT_DATA, false));
        recallConfig.setOutputDefaultExtraFields(
                "true".equals(processorConfig.getOrDefault(ConstantsConfig.OUTPUT_DEFAULT_EXTRA_FIELDS, null)));

        recallConfig.setTriggerCount(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TRIGGER_COUNT, "-1"))));
        recallConfig
            .setTriggerCountParamName(Opt16.ofNullable(processorConfig.get(ConstantsConfig.TRIGGER_COUNT_PARAM_NAME))
                .map(Object::toString)
                .orElse(null));
        recallConfig
            .setMultiTriggerCount((Map<String, Integer>) (processorConfig.get(ConstantsConfig.MULTI_TRIGGER_COUNT)));
        recallConfig.setTriggerSortStrategy(
                (String) processorConfig.getOrDefault(ConstantsConfig.TRIGGER_SORT_STRATEGY, "index"));
        recallConfig.setSortDirection((String) processorConfig.getOrDefault(ConstantsConfig.SORT_DIRECTION, null));
        recallConfig.setTriggerType(TriggerType.getValue(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TRIGGER_TYPE, "0")))));

        boolean cache = "true".equals(processorConfig.getOrDefault(ConstantsConfig.CACHE, null));
        recallConfig.setCache(cache);
        if (recallConfig.getCache()) {
            Object cacheConfig = processorConfig.getOrDefault("cacheConfig", null);
            if (cacheConfig != null) {
                recallConfig
                    .setCacheConfig(JSON.parseObject(JSON.toJSONString(cacheConfig), CacheManager.CacheConfig.class));
            }
            else {
                CacheManager.CacheConfig config = new CacheManager.CacheConfig();
                config.setCacheName(vertex.getName());
                config.setExpireAfterWrite(3);
                recallConfig.setCacheConfig(config);
            }
        }
        return recallConfig;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = vertex.getAnonymousDependency(0).getTarget().getValue(ProcessContext.class);

        AbstractJsfInvoker<T, R, MaterialItems> invoker = getInvoker(processContext);
        invoker.setBizId(processContext.getBizId());
        MaterialItems result = invoker.doInvoke().orElse(null);
        LogUtil.info("recall count:{}", result == null ? 0 : (result.data() == null ? 0 : result.data().size()));
        return emitOutputData(result, 0, MaterialItems.class, result == null ? 0 : result.getOutputCount());
    }

    protected abstract AbstractJsfInvoker<T, R, MaterialItems> getInvoker(ProcessContext processContext);

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.RECALL;
    }

}
