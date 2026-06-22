package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Homepage Mind 多路向量获取处理器
 *
 * 继承 {@link UserEmbFetchProcessor}，复用模型预测逻辑。 获取 512 维用户向量后，切分为 4 路 128 维向量并做 L2 归一化， 通过 4
 * 个 anonymous emit 分别输出，每个 emit 是 List&lt;List&lt;Float&gt;&gt;（完整的 4 路向量列表），供下游
 * TianjiEmbRecallProcessor 通过 vecIndex 配置取对应向量并行使用。
 */
@Slf4j
public class HomepageMindEmbFetchProcessor extends UserEmbFetchProcessor {

    private static final int DEFAULT_SEGMENT_DIM = 128;

    private static final int VECTOR_COUNT = 4;

    /** 切分后每段的维度，默认 128 */
    private int segmentDim = DEFAULT_SEGMENT_DIM;

    /** 是否对切分后的向量做 L2 归一化 */
    private boolean needNorm = true;

    @Override
    protected boolean dataSetUp() {
        // 优先使用 anonymous[0] 作为 ProcessContext，回退到 named
        if (vertex.getAnonymousDependencySize() > 0) {
            vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        }
        else if (vertex.getNamedDependencySize() > 0) {
            vertex.getNamedDependency(0).getTarget().declareType(ProcessContext.class);
        }
        // 声明 4 个 anonymous emit，每个 emit Object（实际为 List<Float>）
        for (int i = 0; i < VECTOR_COUNT; i++) {
            vertex.getAnonymousEmit(i).declareType(Object.class);
        }
        return true;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig,
            com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig commonRecallConfig) {
        super.doInitProcessorConfig(processorConfig, commonRecallConfig);
        segmentDim = parseInt(processorConfig.get("segmentDim"), DEFAULT_SEGMENT_DIM);
        needNorm = parseBoolean(processorConfig.get("needNorm"), true);
        return processorConfig;
    }

    @Override
    protected int doProcess() {
        ProcessContext processContext = resolveProcessContext();
        if (processContext == null) {
            LogUtil.error("homepage mind embed processContext is null");
            return emitEmpty();
        }

        try {
            // 复用父类预测逻辑获取 512 维向量
            List<Float> vector = predictEmbedding(processContext);
            if (vector == null || vector.isEmpty()) {
                return emitEmpty();
            }

            // 切分并归一化为 4 路向量
            List<List<Float>> segments = splitAndNormVectors(vector);
            if (segments.isEmpty()) {
                return emitEmpty();
            }

            // 4 个 emit 分别输出对应的那一路向量 List<Float>
            for (int i = 0; i < VECTOR_COUNT; i++) {
                List<Float> segment = i < segments.size() ? segments.get(i) : null;
                emitOutputData(segment, i, Object.class, 1);
            }
            LogUtil.info("homepage mind embed emit 4 vectors, count={}, firstDim={}", segments.size(),
                    segments.get(0).size());

            return 0;
        }
        catch (Exception e) {
            LogUtil.error("homepage mind embed process failed", e);
            return emitEmpty();
        }
    }

    private int emitEmpty() {
        for (int i = 0; i < VECTOR_COUNT; i++) {
            emitOutputData(null, i, Object.class, 1);
        }
        return -1;
    }

    private List<List<Float>> splitAndNormVectors(List<Float> vector) {
        if (vector.size() % segmentDim != 0) {
            LogUtil.error("homepage mind embed vector size not divisible by segmentDim, size={}, segmentDim={}",
                    vector.size(), segmentDim);
            return new ArrayList<>(0);
        }

        int segmentCount = vector.size() / segmentDim;
        List<List<Float>> result = new ArrayList<>(segmentCount);
        for (int i = 0; i < segmentCount; i++) {
            List<Float> segment = new ArrayList<>(vector.subList(i * segmentDim, (i + 1) * segmentDim));
            if (needNorm) {
                segment = normVector(segment);
            }
            result.add(segment);
        }

        LogUtil.info("homepage mind embed split done, segmentCount={}, needNorm={}", segmentCount, needNorm);
        return result;
    }

    private List<Float> normVector(List<Float> segment) {
        if (segment == null || segment.isEmpty()) {
            return segment;
        }

        double norm = 0.0;
        for (Float v : segment) {
            norm += v.doubleValue() * v.doubleValue();
        }
        norm = Math.sqrt(norm);

        if (norm == 0.0) {
            LogUtil.warn("homepage mind embed zero vector, skip norm");
            return segment;
        }

        List<Float> normalized = new ArrayList<>(segment.size());
        for (Float v : segment) {
            normalized.add((float) (v.doubleValue() / norm));
        }
        return normalized;
    }

    private static int parseInt(Object value, int defaultVal) {
        if (value == null || StringUtils.isBlank(value.toString())) {
            return defaultVal;
        }
        try {
            int dim = Integer.parseInt(value.toString());
            return dim > 0 ? dim : defaultVal;
        }
        catch (NumberFormatException e) {
            LogUtil.error("homepage mind embed config invalid, key=segmentDim, value={}", value);
            return defaultVal;
        }
    }

    private static boolean parseBoolean(Object value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        String str = String.valueOf(value).trim().toLowerCase();
        return "true".equals(str) || "1".equals(str) || "yes".equals(str);
    }

    @SuppressWarnings("unchecked")
    private ProcessContext resolveProcessContext() {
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

}
