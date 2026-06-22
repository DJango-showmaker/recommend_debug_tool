package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.map.MapBuilder;
import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.MvelHelper;
import com.jd.gie.framework.common.util.Opt16;
import lombok.Data;
import one.util.streamex.IntStreamEx;
import org.mvel2.MVEL;

import java.io.Serializable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;

@Data
public class TransformItemAttrProcessor extends FlowProcessor {

    // 支持用表达式对 item中的多个字段进行计算 赋给一个新的字段
    private Map<String, Serializable> compiledFieldMap;

    private CommonRecallConfig recallConfig;

    @Override
    protected boolean dataSetUp() {
        if (vertex.getAnonymousDependencySize() != vertex.getAnonymousEmitSize()) {
            throw new RuntimeException("input output number not equal");
        }
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            vertex.getAnonymousDependency(i).getTarget().declareType(MaterialItems.class);
        }
        for (int i = 0; i < vertex.getAnonymousEmitSize(); i++) {
            vertex.getAnonymousEmit(i).declareType(MaterialItems.class);
        }
        return true;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        compiledFieldMap = Opt16.ofNullable(processorConfig)
            .map(x -> x.entrySet()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, t -> MvelHelper.compile(String.valueOf(t.getValue())))))
            .orElse(Maps.newHashMap());
        return compiledFieldMap;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            MaterialItems items = getAnonymousInput(MaterialItems.class, i);
            transformOneItems(processContext, items);
            emitOutputData(items, i, MaterialItems.class, items.getOutputCount());
        }
        return 0;
    }

    private void transformOneItems(ProcessContext processContext, MaterialItems items) {
        List<Map<String, Object>> itemCtxList = items.data().stream().map(x -> {
            BasicRecallItem item = x.getFieldValue(brBasicRecallItem);
            return MvelHelper.createMvelContext(processContext,
                    MapBuilder.<String, Object>create(new HashMap<>(5)).put("item", item));
        }).collect(Collectors.toList());

        for (Map.Entry<String, Serializable> entry : compiledFieldMap.entrySet()) {
            IntStreamEx.range(items.data().size()).forEach(idx -> {
                SimpleDoc doc = items.data().get(idx);
                Map<String, Object> itemCtx = itemCtxList.get(idx);
                BasicRecallItem item = doc.getFieldValue(brBasicRecallItem);
                if ("matchScore".equals(entry.getKey())) {
                    item.matchScore(NumberUtils.parseDouble(MVEL.executeExpression(entry.getValue(), itemCtx)));
                }
                else {
                    item.extData().put(entry.getKey(), MVEL.executeExpression(entry.getValue(), itemCtx));
                }
            });
        }
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.NORMAL;
    }

}
