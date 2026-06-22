package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.component.common.util.ExceptionUtils;
import com.jd.gie.content.recall.basic.model.data.TraceData;
import com.jd.pfinder.profiler.sdk.PfinderContext;
import com.jd.rec.content.anyflow.framework.ContextUtils;

import java.util.Arrays;

public class TraceUtils {

    private static final String INTERNAL_TRACE_LABEL_KEY = "_internal_is_debug";

    public static void putContextTraceData(TraceData traceData) {
        String traceNodeKey = ContextUtils.getNodeId() + "_trace";
        ContextUtils.set(traceNodeKey, traceData);
    }

    public static TraceData getContextTraceData() {
        String traceNodeKey = ContextUtils.getNodeId() + "_trace";
        return ContextUtils.get(traceNodeKey);
    }

    public static void putTraceDebug(boolean isDebug) {
        ContextUtils.set(INTERNAL_TRACE_LABEL_KEY, isDebug);
    }

    public static boolean isTraceDebug() {
        Boolean obj = ContextUtils.get(INTERNAL_TRACE_LABEL_KEY);
        return obj != null && obj;
    }

    public static void cleanTraceDebug() {
        ContextUtils.remove(INTERNAL_TRACE_LABEL_KEY);
    }

    public static String getTraceId() {
        return PfinderContext.getInstance().traceId();
    }

    public static void addTraceLog(String msg) {
        TraceData traceData = TraceUtils.getContextTraceData();
        traceData.addTraceData(msg);
    }

    public static void addTraceLog(String formatter, Object... msgs) {
        if (TraceUtils.isTraceDebug()) {
            TraceData traceData = TraceUtils.getContextTraceData();
            Object[] arr = Arrays.stream(msgs).map(ObjectMapperUtils::convertObj).toArray(Object[]::new);
            String newFormat;
            if (formatter.contains("{}")) {
                newFormat = formatter.replace("{}", "%s");
            }
            else {
                newFormat = formatter;
            }
            traceData.addTraceData(String.format(newFormat, arr));
        }
    }

    public static void traceLogConvert(String formatter, Object... msgs) {
        if (TraceUtils.isTraceDebug()) {
            StringBuilder newFormat = new StringBuilder(formatter.replace("{}", "%s"));
            for (int i = 0; i < msgs.length; i++) {
                if (msgs[i] instanceof Exception) {
                    Exception ex = (Exception) msgs[i];
                    msgs[i] = ex.getMessage() + "\n" + ExceptionUtils.getStackTrace(ex);
                    newFormat.append(" {}");
                }
            }
            addTraceLog(newFormat.toString(), msgs);
        }
    }

}
