package com.jd.gie.content.recall.basic.operator.utils;

import com.alibaba.fastjson2.JSON;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

@Slf4j
public class LogUtil {

    public static void info(Map<String, Object> logMap) {
        log.info(JSON.toJSONString(logMap));
    }

    public static void info(String formatter, Object... msgs) {
        if (log.isInfoEnabled()) {
            // 高效地构建格式化字符串和参数数组
            String tempFormatter = "{} {} {} " + formatter;
            Object nodeId = ContextUtils.getNodeId();
            Object graphId = ContextUtils.getGraphId();
            Object requestId = ContextUtils.getRequestId();

            Object[] tempMsgs;
            if (msgs.length == 0) {
                tempMsgs = new Object[] { nodeId, graphId, requestId };
            }
            else {
                tempMsgs = new Object[msgs.length + 3];
                tempMsgs[0] = nodeId;
                tempMsgs[1] = graphId;
                tempMsgs[2] = requestId;
                System.arraycopy(msgs, 0, tempMsgs, 3, msgs.length);
            }

            log.info(tempFormatter, tempMsgs);
        }
        TraceUtils.traceLogConvert(formatter, msgs);
    }

    public static void warn(String formatter, Object... msgs) {
        if (log.isWarnEnabled()) {
            String tempFormatter = "{} {} {} " + formatter;
            Object nodeId = ContextUtils.getNodeId();
            Object graphId = ContextUtils.getGraphId();
            Object requestId = ContextUtils.getRequestId();

            Object[] tempMsgs;
            if (msgs.length == 0) {
                tempMsgs = new Object[] { nodeId, graphId, requestId };
            }
            else {
                tempMsgs = new Object[msgs.length + 3];
                tempMsgs[0] = nodeId;
                tempMsgs[1] = graphId;
                tempMsgs[2] = requestId;
                System.arraycopy(msgs, 0, tempMsgs, 3, msgs.length);
            }

            log.warn(tempFormatter, tempMsgs);
        }
        TraceUtils.traceLogConvert(formatter, msgs);
    }

    public static void error(String formatter, Object... msgs) {
        if (log.isErrorEnabled()) {
            // 高效地构建格式化字符串和参数数组
            String tempFormatter = "{} {} {} " + formatter;
            Object nodeId = ContextUtils.getNodeId();
            Object graphId = ContextUtils.getGraphId();
            Object requestId = ContextUtils.getRequestId();

            Object[] tempMsgs;
            if (msgs.length == 0) {
                tempMsgs = new Object[] { nodeId, graphId, requestId };
            }
            else {
                tempMsgs = new Object[msgs.length + 3];
                tempMsgs[0] = nodeId;
                tempMsgs[1] = graphId;
                tempMsgs[2] = requestId;
                System.arraycopy(msgs, 0, tempMsgs, 3, msgs.length);
            }

            log.error(tempFormatter, tempMsgs);
        }
        TraceUtils.traceLogConvert(formatter, msgs);
    }

    public static boolean isDebugEnabled() {
        return TraceUtils.isTraceDebug();
    }

    public static boolean isInfoEnabled() {
        return TraceUtils.isTraceDebug();
    }

    public static boolean isWarnEnabled() {
        return TraceUtils.isTraceDebug();
    }

    public static boolean isErrorEnabled() {
        return TraceUtils.isTraceDebug();
    }

    public static void debug(String formatter, Object... msgs) {
        if (log.isDebugEnabled()) {
            // 高效地构建格式化字符串和参数数组
            String tempFormatter = "{} {} {} " + formatter;
            Object nodeId = ContextUtils.getNodeId();
            Object graphId = ContextUtils.getGraphId();
            Object requestId = ContextUtils.getRequestId();

            Object[] tempMsgs;
            if (msgs.length == 0) {
                tempMsgs = new Object[] { nodeId, graphId, requestId };
            }
            else {
                tempMsgs = new Object[msgs.length + 3];
                tempMsgs[0] = nodeId;
                tempMsgs[1] = graphId;
                tempMsgs[2] = requestId;
                System.arraycopy(msgs, 0, tempMsgs, 3, msgs.length);
            }

            log.debug(tempFormatter, tempMsgs);
        }
        TraceUtils.traceLogConvert(formatter, msgs);
    }

}
