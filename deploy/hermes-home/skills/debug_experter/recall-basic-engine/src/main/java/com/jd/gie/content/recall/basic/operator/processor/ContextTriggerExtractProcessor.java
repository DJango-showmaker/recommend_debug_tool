package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.gie.content.recall.basic.operator.utils.TriggerUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.Data;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;

/**
 * 通过 TriggerUtils.parseContextTrigger 根据配置化 key 获取 TriggerItem 列表并输出。
 */
@Slf4j
@Data
public class ContextTriggerExtractProcessor extends FlowProcessor {

    private String triggerName;

    private String outputName;

    private int triggerCount;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    protected Object doInitProcessorConfig(java.util.Map<String, Object> processorConfig,
            CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        triggerName = (String) processorConfig.get("triggerName");
        if (!StringUtils.hasText(triggerName)) {
            throw new IllegalArgumentException("triggerName config is required");
        }
        triggerCount = parseInt(processorConfig.get("triggerCount"));
        outputName = (String) processorConfig.getOrDefault("outputName", "trigger");
        return null;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);
        List<TriggerItem> triggerItems = TriggerUtils.parseContextTrigger(triggerName, processContext);
        if (triggerItems == null || triggerItems.isEmpty()) {
            return emitOutputData(new MaterialItems(Collections.emptyList()), 0, MaterialItems.class, 0);
        }

        List<TriggerItem> finalItems = triggerItems;
        if (triggerCount > 0 && triggerItems.size() > triggerCount) {
            finalItems = triggerItems.subList(0, triggerCount);
        }

        MaterialItems items = MaterialItems.fromTriggerItems(finalItems);
        processContext.addContextData(outputName, items.data());
        LogUtil.info("context trigger {} count:{}", triggerName, items.getOutputCount());
        return emitOutputData(items, 0, MaterialItems.class, items.getOutputCount());
    }

    private int parseInt(Object value) {
        if (value == null) {
            return -1;
        }
        String str = value.toString();
        if (!StringUtils.hasText(str)) {
            return -1;
        }
        try {
            return Integer.parseInt(str);
        }
        catch (NumberFormatException ignore) {
            return -1;
        }
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.TRIGGER;
    }

}
