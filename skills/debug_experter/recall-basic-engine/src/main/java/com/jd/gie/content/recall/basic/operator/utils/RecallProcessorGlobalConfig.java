package com.jd.gie.content.recall.basic.operator.utils;

import lombok.Data;

@Data
public class RecallProcessorGlobalConfig {

    private boolean enableAsyncTimeout;

    private boolean enableProcessorTimeoutAutoAbort;

    private int globalTimeout;

    private boolean enableEssential;

}
