package com.jd.gie.content.recall.basic.operator.processor.common;

import com.jd.gie.content.recall.basic.api.FlowProcessor;

public abstract class AbstractSimpleDataProcessor extends FlowProcessor {

    @Override
    protected boolean dataSetUp() {
        return true;
    }

}
