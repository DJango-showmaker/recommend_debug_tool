package com.jd.gie.content.recall.basic.operator.processor.rag;

import cn.hutool.core.util.NumberUtil;
import com.jd.gie.content.recall.basic.model.EmbRecallConfig;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.TianjiRecallConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.rag.TianjiEmbRecallInvoker;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Map;

@Slf4j
@Data
public class TianjiEmbRecallProcessor extends AbstractEmbRecallProcessor {

    private EmbRecallConfig recallConfig = new TianjiRecallConfig();

    @Override
    protected boolean dataSetUp() {
        // 优先使用 anonymous 依赖：anonymous[0] = ProcessContext, anonymous[1+] = Object 向量
        if (vertex.getAnonymousDependencySize() > 0) {
            vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
            for (int i = 1; i < vertex.getAnonymousDependencySize(); i++) {
                vertex.getAnonymousDependency(i).getTarget().declareType(Object.class);
            }
        }
        // 回退到 named 依赖以兼容旧 DAG
        else if (vertex.getNamedDependencySize() > 0) {
            vertex.getNamedDependency(0).getTarget().declareType(ProcessContext.class);
            for (int i = 1; i < vertex.getNamedDependencySize(); i++) {
                vertex.getNamedDependency(i).getTarget().declareType(Object.class);
            }
        }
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
        TianjiRecallConfig tianjiConfig = (TianjiRecallConfig) this.recallConfig;
        tianjiConfig.setAssemblyQuery((String) processorConfig.getOrDefault("assemblyQuery", null));
        tianjiConfig.setKvPairs((Map<String, String>) processorConfig.getOrDefault("kvPairs", null));
        tianjiConfig.setSqlTimeout(parseInt(processorConfig.get("sqlTimeout"), 0));
        tianjiConfig.setEmbeddingDim(parseInt(processorConfig.get("embeddingDim"), 0));
        tianjiConfig.setParallelism(parseInt(processorConfig.get("parallelism"), 0));
        tianjiConfig.setNeedNormVec(parseBoolean(processorConfig.get("needNormVec"), false));
        tianjiConfig
            .setMergeMode(toStringValue(processorConfig.get("mergeMode"), TianjiRecallConfig.MERGE_MODE_GLOBAL));
        return tianjiConfig;
    }

    private int parseInt(Object value, int defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        try {
            return NumberUtil.parseInt(String.valueOf(value));
        }
        catch (Exception e) {
            LogUtil.warn("parse int config failed, value={}, use default={}", value, defaultValue);
            return defaultValue;
        }
    }

    private boolean parseBoolean(Object value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        String strValue = String.valueOf(value).trim().toLowerCase();
        if ("true".equals(strValue) || "1".equals(strValue) || "yes".equals(strValue)) {
            return true;
        }
        if ("false".equals(strValue) || "0".equals(strValue) || "no".equals(strValue)) {
            return false;
        }
        LogUtil.warn("parse boolean config failed, value={}, use default={}", value, defaultValue);
        return defaultValue;
    }

    private String toStringValue(Object value, String defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        String str = String.valueOf(value).trim().toLowerCase();
        return StringUtils.isNotBlank(str) ? str : defaultValue;
    }

    @Override
    public int doInvokeProcess() {
        // 获取 ProcessContext：优先 named[0]，其次 anonymous[0]，最后 graphContext
        ProcessContext processContext = getProcessContext();
        if (processContext == null) {
            LogUtil.error("tianji recall processContext is null");
            return emitOutputData(null, 0, MaterialItems.class, 0);
        }

        // 从额外依赖读取向量（named 或 anonymous）
        List<Float> queryVec = resolveQueryVector();

        TianjiEmbRecallInvoker invoker = new TianjiEmbRecallInvoker(getRecallConfig().getDataSource(processContext),
                buildInvokerParam(processContext));
        invoker.setType(getRecallConfig().getType());
        invoker.setTimeout(getRecallConfig().getTimeout());
        invoker.setBizId(processContext.getBizId());
        if (queryVec != null) {
            invoker.setQueryVec(queryVec);
        }
        MatchDocs<SimpleDoc> result = invoker.doInvoke().orElse(MatchDocs.EMPTY_DOCS);
        LogUtil.info("tianji recall count:{}", result.getData().size());
        MaterialItems emitItem = new MaterialItems(result.getData());
        return emitOutputData(emitItem, 0, MaterialItems.class, emitItem.getOutputCount());
    }

    private ProcessContext getProcessContext() {
        // 优先 anonymous[0]
        if (vertex.getAnonymousDependencySize() > 0) {
            return vertex.getAnonymousDependency(0).getTarget().getValue(ProcessContext.class);
        }
        // 回退 named[0]
        if (vertex.getNamedDependencySize() > 0) {
            return vertex.getNamedDependency(0).getTarget().getValue(ProcessContext.class);
        }
        return vertex.getGraphContext(ProcessContext.class);
    }

    /**
     * 解析查询向量：从依赖读取 List<Float>
     */
    @SuppressWarnings("unchecked")
    private List<Float> resolveQueryVector() {
        // 优先从 anonymous[1+] 找向量
        for (int i = 1; i < vertex.getAnonymousDependencySize(); i++) {
            Object value = vertex.getAnonymousDependency(i).getTarget().getValue();
            List<Float> vector = extractVector(value, i);
            if (vector != null && !vector.isEmpty()) {
                return vector;
            }
        }
        // 回退从 named[1+] 找向量
        for (int i = 1; i < vertex.getNamedDependencySize(); i++) {
            Object value = vertex.getNamedDependency(i).getTarget().getValue();
            List<Float> vector = extractVector(value, i);
            if (vector != null && !vector.isEmpty()) {
                return vector;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private List<Float> extractVector(Object value, int depIndex) {
        if (value instanceof List) {
            List<Float> vector = (List<Float>) value;
            if (!vector.isEmpty()) {
                LogUtil.info("tianji recall resolved vector from dependency[{}], dim={}", depIndex, vector.size());
                return vector;
            }
        }
        return null;
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.RECALL;
    }

}
