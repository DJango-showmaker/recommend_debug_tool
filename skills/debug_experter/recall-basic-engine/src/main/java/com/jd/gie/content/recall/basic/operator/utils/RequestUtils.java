package com.jd.gie.content.recall.basic.operator.utils;

import cn.hutool.core.util.StrUtil;
import com.jd.gie.content.recall.basic.constants.Constants;
import com.jd.gie.core.model.consts.StringPool;
import com.jd.gie.framework.common.config.context.ContextHolder;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.laf.config.common.statement.operator.internal.In;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.arrow.flatbuf.Int;

import java.util.List;
import java.util.Map;

@Slf4j
public class RequestUtils {

    public static Opt16<Object> getProcessContextValue(ProcessContext processContext, String key) {
        if (key.contains(StringPool.DOT)) {
            List<String> parts = StrUtil.split(key, StringPool.DOT);
            Opt16<Object> val = ProcessContextUtil.getValueFromProcessContext(processContext, parts.get(0));
            return Opt16
                .ofNullable(val.filter(o -> o instanceof Map).map(o -> ((Map) o).get(parts.get(1))).orElse(null));
        }
        else {
            return ProcessContextUtil.getValueFromProcessContext(processContext, key);
        }
    }

    public static Object getContextData(ProcessContext processContext, String key) {
        Map<String, ContextHolder<Object>> contextData = processContext.getContextData();
        if (contextData == null) {
            return null;
        }
        ContextHolder<Object> value = contextData.get(key);
        if (value == null) {
            return null;
        }
        else {
            return value.getValue();
        }
    }

    public static long getRequestStartTime(ProcessContext processContext) {
        Object value = getContextData(processContext, Constants.REQUEST_START_TIME);
        if (value == null) {
            return -1L;
        }
        else {
            return value instanceof Long ? (Long) value : -1L;
        }
    }

    public static int getRequestTimeOutValue(ProcessContext processContext) {
        Object value = getContextData(processContext, Constants.REQUEST_TIMEOUT);
        if (value == null) {
            return -1;
        }
        else {
            return value instanceof Integer ? (Integer) value : -1;
        }
    }

    public static boolean isRequestTimeout(ProcessContext processContext) {
        int timeOutVal = getRequestTimeOutValue(processContext);
        if (timeOutVal <= 0) {
            return false;
        }
        long startTime = getRequestStartTime(processContext);
        if (startTime <= 0) {
            return false;
        }
        long curTime = System.currentTimeMillis();
        return curTime - startTime > timeOutVal * 1.1;
    }

    public static void setRequestExpId(String expId) {
        if (expId != null) {
            ContextUtils.set("recallExpId", expId);
        }
    }

    public static String getRequestExpId() {
        return ContextUtils.get("recallExpId");
    }

    public static void setRequestContext(ProcessContext context) {
        if (context != null) {
            ContextUtils.set("requestContextValue", context);
        }
    }

    public static ProcessContext getRequestContext() {
        return ContextUtils.get("requestContextValue");
    }

}
