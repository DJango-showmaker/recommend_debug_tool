package com.jd.gie.content.recall.basic.operator.utils;

import lombok.extern.slf4j.Slf4j;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import java.util.HashMap;
import java.util.Map;

import com.jd.gie.content.recall.basic.config.ConstantsConfig;

@Slf4j
public class RecallParamUtils {

    public static Integer getParamMatchCount(ProcessContext processContext, CommonRecallConfig recallConfig) {
        if (recallConfig.getMatchCountParamName() == null || recallConfig.getMatchCountParamName().isEmpty()) {
            return recallConfig.getMatchCount();
        }
        Opt16<Object> tempValue = RequestUtils.getProcessContextValue(processContext,
                recallConfig.getMatchCountParamName());
        if (!tempValue.isPresent()) {
            return recallConfig.getMatchCount();
        }
        return toIntOrDefault(tempValue.get(), recallConfig.getMatchCount());
    }

    public static Integer getParamTriggerCount(ProcessContext processContext, CommonRecallConfig recallConfig) {
        if (recallConfig.getTriggerCountParamName() == null || recallConfig.getTriggerCountParamName().isEmpty()) {
            return recallConfig.getTriggerCount();
        }
        Opt16<Object> tempValue = RequestUtils.getProcessContextValue(processContext,
                recallConfig.getTriggerCountParamName());
        if (!tempValue.isPresent()) {
            return recallConfig.getTriggerCount();
        }
        return toIntOrDefault(tempValue.get(), recallConfig.getTriggerCount());
    }

    public static Integer getParamTriggerCountPerKey(ProcessContext processContext, CommonRecallConfig recallConfig) {
        if (recallConfig.getTriggerCountPerKeyParamName() == null
                || recallConfig.getTriggerCountPerKeyParamName().isEmpty()) {
            return recallConfig.getTriggerCountPerKey();
        }
        Opt16<Object> tempValue = RequestUtils.getProcessContextValue(processContext,
                recallConfig.getTriggerCountPerKeyParamName());
        if (!tempValue.isPresent()) {
            return recallConfig.getTriggerCountPerKey();
        }
        return toIntOrDefault(tempValue.get(), recallConfig.getTriggerCountPerKey());
    }

    /**
     * Get mergeTopN param from context
     */
    public static Integer getMergeTopN(ProcessContext processContext, Integer defaultValue) {
        Opt16<Object> tempValue = RequestUtils.getProcessContextValue(processContext, ConstantsConfig.MERGE_TOP_N);
        if (!tempValue.isPresent()) {
            return defaultValue;
        }
        return toIntOrDefault(tempValue.get(), defaultValue);
    }

    private static Integer toIntOrDefault(Object v, Integer d) {
        if (v == null) {
            return d;
        }
        if (v instanceof Number) {
            return ((Number) v).intValue();
        }
        if (v instanceof CharSequence) {
            String s = v.toString().trim();
            if (s.isEmpty()) {
                return d;
            }
            try {
                return NumberUtils.parseNumber(s, Integer.class);
            }
            catch (Exception e) {
                LogUtil.error("parse number {} to int failed", s, e);
                return d;
            }
        }
        return d;
    }

    public static Integer getParamBehaviorCount(ProcessContext processContext, CommonRecallConfig recallConfig) {
        if (recallConfig.getBehaviorCountParamName() == null || recallConfig.getBehaviorCountParamName().isEmpty()) {
            return recallConfig.getBehaviorCount();
        }
        Opt16<Object> tempValue = RequestUtils.getProcessContextValue(processContext,
                recallConfig.getBehaviorCountParamName());
        if (!tempValue.isPresent()) {
            return recallConfig.getBehaviorCount();
        }
        return toIntOrDefault(tempValue.get(), recallConfig.getBehaviorCount());
    }

    public static Map<String, Integer> getParamBehaviorLimit(ProcessContext processContext,
            CommonRecallConfig recallConfig) {
        if (recallConfig.getBehaviorLimitParamName() == null || recallConfig.getBehaviorLimitParamName().isEmpty()) {
            return recallConfig.getBehaviorLimit();
        }
        Opt16<Object> tempValue = RequestUtils.getProcessContextValue(processContext,
                recallConfig.getBehaviorLimitParamName());
        if (!tempValue.isPresent()) {
            return recallConfig.getBehaviorLimit();
        }
        return toMapOrDefault(tempValue.get(), recallConfig.getBehaviorLimit());
    }

    private static Map<String, Integer> toMapOrDefault(Object v, Map<String, Integer> d) {
        if (v == null) {
            return d;
        }
        if (v instanceof Map) {
            try {
                Map<?, ?> tempMap = (Map<?, ?>) v;
                Map<String, Integer> result = new HashMap<>();
                for (Map.Entry<?, ?> entry : tempMap.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null) {
                        Object value = entry.getValue();
                        if (value instanceof Number) {
                            result.put(entry.getKey().toString(), ((Number) value).intValue());
                        }
                        else if (value instanceof String) {
                            String valueStr = ((String) value).trim();
                            if (!valueStr.isEmpty()) {
                                result.put(entry.getKey().toString(), Integer.valueOf(valueStr));
                            }
                        }
                    }
                }
                return result;
            }
            catch (Exception e) {
                LogUtil.error("cast map failed", e);
                return d;
            }
        }
        if (v instanceof CharSequence) {
            String s = v.toString().trim();
            if (s.isEmpty()) {
                return d;
            }
            try {
                // Assuming JSON string
                return JSON.parseObject(s, new TypeReference<Map<String, Integer>>() {
                });
            }
            catch (Exception e) {
                LogUtil.error("parse map {} failed", s, e);
                return d;
            }
        }
        return d;
    }

}
