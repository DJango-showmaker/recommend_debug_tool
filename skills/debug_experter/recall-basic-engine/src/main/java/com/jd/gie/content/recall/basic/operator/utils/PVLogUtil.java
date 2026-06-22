package com.jd.gie.content.recall.basic.operator.utils;

import com.alibaba.fastjson2.JSON;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

@Slf4j
public class PVLogUtil {

    public static void info(Map<String, Object> logMap) {
        log.info(JSON.toJSONString(logMap));
    }

}
