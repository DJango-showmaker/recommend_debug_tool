package com.jd.gie.content.recall.basic.operator.utils;

import com.alibaba.fastjson2.JSON;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

/**
 * 业务计数日志输出工具
 */
@Slf4j
public class BizCounterLogUtil {

    public static void info(Map<String, Object> logMap) {
        log.info("BizCounter: {}", JSON.toJSONString(logMap));
    }

}
