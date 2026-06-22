package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;

@Slf4j
@Data
public class MainPageLiveSkuFilterProcessor extends FlowProcessor {

    private CommonRecallConfig recallConfig;

    @Override
    public int config(Object originOption, Consumer<Object> option) {
        option.accept(originOption);
        return 0;
    }

    @Override
    protected boolean dataSetUp() {
        vertex.getNamedDependency(0).getTarget().declareType(MaterialItems.class);
        vertex.getNamedDependency(1).getTarget().declareType(Set.class);
        vertex.getNamedEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        return super.afterInitProcessorConfig(config);
    }

    @Override
    public int doProcess() {
        MaterialItems items = getAnonymousInput(MaterialItems.class, 0);
        Set<?> invalidItemKeys = getAnonymousInput(Set.class, 1);
        MaterialItems newItems = filterInvalidItem(items, invalidItemKeys);
        return emitOutputData(newItems, 0, MaterialItems.class, items.getOutputCount());
    }

    private MaterialItems filterInvalidItem(MaterialItems items, Set<?> invalidItemKeys) {
        if (items == null || items.data() == null || items.data().isEmpty()) {
            return items;
        }
        if (CollectionUtils.isEmpty(invalidItemKeys)) {
            return items;
        }
        List<SimpleDoc> data = items.data();
        Set<String> invalidKeySet = invalidItemKeys.stream().map(Object::toString).collect(Collectors.toSet());
        List<SimpleDoc> newData = data.stream()
            .filter(x -> !invalidKeySet.contains((x.<BasicRecallItem>getFieldValue(brBasicRecallItem).recallItemKey())))
            .collect(Collectors.toList());
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("after filter %s %s", data.size(), newData.size());
        }
        return new MaterialItems(newData);
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.CONTEXT;
    }

}
