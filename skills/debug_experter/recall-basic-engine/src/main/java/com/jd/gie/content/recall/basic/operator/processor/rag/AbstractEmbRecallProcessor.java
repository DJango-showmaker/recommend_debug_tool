package com.jd.gie.content.recall.basic.operator.processor.rag;

import cn.hutool.core.util.NumberUtil;
import com.alibaba.fastjson2.JSON;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.EmbRecallConfig;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.data.FilterOperationConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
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

@Slf4j
@Data
public abstract class AbstractEmbRecallProcessor extends FlowProcessor {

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
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig commonRecallConfig) {
        super.doInitProcessorConfig(processorConfig, commonRecallConfig);
        EmbRecallConfig recallConfig = (EmbRecallConfig) commonRecallConfig;
        recallConfig.setDataSource((String) processorConfig.get(ConstantsConfig.DATA_SOURCE));
        recallConfig.setTopN(NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault("topN", "0"))));
        recallConfig.setTopNParamName((String) processorConfig.getOrDefault("topNParamName", null));
        recallConfig.setQueryVecParamName((String) processorConfig.getOrDefault("queryVecParamName", null));
        recallConfig.setRequestParams((Map<String, Object>) processorConfig.getOrDefault("requestParams", null));
        recallConfig.setReqFilters(JSON.parseArray(JSON.toJSONString(processorConfig.getOrDefault("reqFilters", null)),
                FilterOperationConfig.class));
        recallConfig.setDefaultFilters(JSON.parseArray(
                JSON.toJSONString(processorConfig.getOrDefault("defaultFilters", null)), FilterOperationConfig.class));
        recallConfig.setSourceFields((List<String>) processorConfig.getOrDefault("sourceIncludes", null));
        recallConfig.setEmbIndexName((String) processorConfig.getOrDefault("embIndexName", null));
        recallConfig.setMinScore((Double) processorConfig.getOrDefault("minScore", 0.0));
        recallConfig.setPkField((String) processorConfig.get("pk_field"));

        recallConfig.setOptionConfigKey(option());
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

        recallConfig.setFilterContextData(
                "true".equals(processorConfig.getOrDefault(ConstantsConfig.FILTER_CONTEXT_DATA, "true")));

        return recallConfig;
    }

    @Override
    public int doProcess() {
        return doInvokeProcess();
    }

    protected abstract int doInvokeProcess();

    protected BasicRecallInvokeParam buildInvokerParam(ProcessContext processContext) {
        BasicRecallInvokeParam invokerParam = new BasicRecallInvokeParam();
        invokerParam.cache(Boolean.TRUE.equals(getRecallConfig().getCache()));
        invokerParam.cacheConfig(getRecallConfig().getCacheConfig());
        invokerParam.processContext(processContext);
        invokerParam.rowConfig(getRecallConfig().getRowConfig());
        invokerParam.poolIdKey(getRecallConfig().getPoolIdKey());
        invokerParam.extraFields(getRecallConfig().getExtraFields());
        invokerParam.outputDefaultExtraFields(getRecallConfig().isOutputDefaultExtraFields());
        invokerParam.recallConfig(getRecallConfig());
        return invokerParam;
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.RECALL;
    }

}
