package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.framework.common.util.Opt16;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import one.util.streamex.IntStreamEx;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@Slf4j
@Data
public class ConcatMultiRecallItemsProcessor extends FlowProcessor {

    private CommonRecallConfig recallConfig;

    @Override
    public int config(Object originOption, Consumer<Object> option) {
        option.accept(originOption);
        return 0;
    }

    protected boolean afterInitProcessorConfig(Object config) {
        return super.afterInitProcessorConfig(config);
    }

    protected boolean dataSetUp() {
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            vertex.getAnonymousDependency(i).getTarget().declareType(MaterialItems.class);
        }
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    public int doProcess() {
        if (vertex.getAnonymousDependencySize() > 0) {
            int totalSize = IntStreamEx.range(vertex.getAnonymousDependencySize())
                .map(i -> Opt16.ofNullable(getAnonymousInput(MaterialItems.class, i))
                    .map(t -> t.data() == null ? 0 : t.data().size())
                    .orElse(0))
                .sum();
            List<SimpleDoc> data = new ArrayList<>(totalSize);
            for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
                MaterialItems temp = getAnonymousInput(MaterialItems.class, i);
                if (temp != null && temp.data() != null) {
                    data.addAll(temp.data());
                }
            }
            MaterialItems depItems = new MaterialItems(data);
            return emitOutputData(depItems, 0, MaterialItems.class, depItems.getOutputCount());
        }
        return emitOutputData(null, 0, MaterialItems.class, 0);
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.NORMAL;
    }

}
