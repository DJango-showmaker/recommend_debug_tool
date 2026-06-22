package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

@Slf4j
@Data
public class ConcatMultiTriggersProcessor extends FlowProcessor {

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
        MaterialItems depItems = new MaterialItems(Collections.emptyList());
        if (vertex.getAnonymousDependencySize() > 0) {
            List<SimpleDoc> data = new ArrayList<>();
            for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
                MaterialItems temp = getAnonymousInput(MaterialItems.class, i);
                if (temp != null) {
                    data.addAll(temp.data());
                }
            }
            depItems = new MaterialItems(data);
        }
        return emitOutputData(depItems, 0, MaterialItems.class, depItems.getOutputCount());
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.NORMAL;
    }

}
