package com.jd.gie.content.recall.basic.operator.utils;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerType;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
public class TriggerUtils {

    @NotNull
    public static List<TriggerItem> parseContextTrigger0(String triggerParam, ProcessContext processContext) {
        String value = (String) ProcessContextUtil.getValueFromProcessContext(processContext, triggerParam)
            .orElse(null);
        if (StringUtils.isEmpty(value)) {
            if (TraceUtils.isTraceDebug()) {
                TraceUtils.addTraceLog("trigger empty:" + triggerParam);
            }
            return Collections.emptyList();
        }

        List<String> strs = StrUtil.split(value, ";", true, true);
        return strs.stream().map(x -> {
            List<String> values = StrUtil.split(x, ",", true, true);
            TriggerItem item = new TriggerItem();
            item.triggerKey(values.get(0));
            if (values.size() > 1) {
                item.triggerScore(NumberUtil.parseDouble(values.get(1), 1.0));
            }
            if (values.size() > 2) {
                item.triggerName(values.get(2));
            }
            if (values.size() > 3) {
                item.triggerType(TriggerType.getValue(NumberUtil.parseInt(values.get(3), 0)));
            }
            return item;
        }).collect(Collectors.toList());
    }

    public static List<TriggerItem> parseContextTrigger(String triggerParam, ProcessContext processContext) {
        if (triggerParam == null) {
            return null;
        }
        // 先尝试直接从processContext中获取List<TriggerItem>
        try {
            Object contextData = ProcessContextUtil.getValueFromProcessContext(processContext, triggerParam)
                .orElse(null);

            // 检查是否直接是List<TriggerItem>类型
            if (contextData instanceof List) {
                List<?> contextList = (List<?>) contextData;
                if (!contextList.isEmpty() && contextList.get(0) instanceof SimpleDoc) {
                    List<TriggerItem> triggerItems = ((List<SimpleDoc>) contextList).stream()
                        .map(row -> (TriggerItem) row.getFieldValue("triggeritem"))
                        .collect(Collectors.toList());
                    if (TraceUtils.isTraceDebug()) {
                        TraceUtils.addTraceLog("Found TriggerItem list directly in context: " + triggerItems.size());
                    }
                    return triggerItems;
                }
                else {
                    return Collections.emptyList();
                }
            }
        }
        catch (Exception e) {
            log.warn("Failed to get TriggerItem list directly from context: {}", e.getMessage());
        }

        return parseContextTrigger0(triggerParam, processContext);
    }

}
