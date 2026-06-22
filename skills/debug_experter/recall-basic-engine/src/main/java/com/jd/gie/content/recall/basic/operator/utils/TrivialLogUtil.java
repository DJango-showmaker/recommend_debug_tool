package com.jd.gie.content.recall.basic.operator.utils;

import com.alibaba.fastjson2.JSON;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

@Slf4j
public class TrivialLogUtil {

    public static void info(Map<String, Object> logMap) {
        log.info(JSON.toJSONString(logMap));
    }

    public static void info(String formatter, Object... msgs) {
        if (log.isInfoEnabled()) {
            log.info(formatter, msgs);
        }
        TraceUtils.traceLogConvert(formatter, msgs);
    }

    public static void warn(String formatter, Object... msgs) {
        if (log.isWarnEnabled()) {
            log.warn(formatter, msgs);
        }
        TraceUtils.traceLogConvert(formatter, msgs);
    }

    public static void error(String formatter, Object... msgs) {
        if (log.isErrorEnabled()) {
            log.error(formatter, msgs);
        }
        TraceUtils.traceLogConvert(formatter, msgs);
    }

    public static void debug(String formatter, Object... msgs) {
        if (log.isDebugEnabled()) {
            log.debug(formatter, msgs);
        }
        TraceUtils.traceLogConvert(formatter, msgs);
    }

}
