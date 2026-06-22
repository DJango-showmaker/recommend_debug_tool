package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;

@Slf4j
@Data
public class WithDependencyProcessor extends FlowProcessor {

    private CommonRecallConfig recallConfig;

    protected boolean dataSetUp() {
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            vertex.getAnonymousDependency(i).getTarget().declareType(MaterialItems.class);
        }
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    public int doProcess() {
        return emitOutputData(new MaterialItems(Collections.emptyList()), 0, MaterialItems.class, 0);
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.NORMAL;
    }

}
