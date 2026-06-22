package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;

@Slf4j
@Data
public class WithContextDependencyProcessor extends FlowProcessor {

    private CommonRecallConfig recallConfig;

    protected boolean dataSetUp() {
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            vertex.getAnonymousDependency(i).getTarget().declareType(ProcessContext.class);
        }
        vertex.getAnonymousEmit(0).declareType(ProcessContext.class);
        return true;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);
        return emitOutputData(processContext, 0, ProcessContext.class, 1);
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.NORMAL;
    }

}
