package com.jd.gie.content.recall.basic.operator.processor.common;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.Data;

import java.util.function.Consumer;

@Data
public class IdentityContextProcessor extends FlowProcessor {

    private CommonRecallConfig recallConfig;

    @Override
    public int config(Object originOption, Consumer<Object> option) {
        option.accept(originOption);
        return 0;
    }

    protected boolean dataSetUp() {
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            vertex.getAnonymousDependency(i).getTarget().declareType(ProcessContext.class);
        }
        vertex.getAnonymousEmit(0).declareType(ProcessContext.class);
        return true;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        return super.afterInitProcessorConfig(config);
    }

    @Override
    public int doProcess() {
        ProcessContext context = vertex.getAnonymousDependency(0).getTarget().getValue();
        return emitOutputData(context, 0, ProcessContext.class, 1);
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.NORMAL;
    }

}
