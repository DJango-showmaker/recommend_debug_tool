package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.rec.content.anyflow.framework.ContextUtils;

public class RecallMonitorUtils {

    public static String PROCESSOR_PROCESS_KEY = "processor.doProcess";

    public static String PROCESSOR_AUTO_ABORT_KEY = "processor.auto.abort";

    public static String PROCESSOR_TIMEOUT_KEY = "processor.process.timeout";

    public static String getEnvUmpKey(String key) {
        String env = ContextUtils.get("ENV");
        if (env == null) {
            env = BeansHolder.getInstance().getEnvHolder().isPre() ? "pre" : "prod";
        }
        return env + "_" + key;
    }

}
