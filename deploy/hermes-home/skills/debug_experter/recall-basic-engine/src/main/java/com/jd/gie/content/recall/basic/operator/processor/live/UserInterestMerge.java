package com.jd.gie.content.recall.basic.operator.processor.live;

import cn.hutool.core.util.NumberUtil;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.util.Opt16;

import java.util.*;
import java.util.stream.Collectors;

// 合并用户的sku兴趣，一期只进行去重
public class UserInterestMerge extends FlowProcessor {

    @Override
    protected boolean dataSetUp() {
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            vertex.getAnonymousDependency(i).getTarget().declareType(MaterialItems.class);
        }
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    protected MaterialItems getInputData() {
        MaterialItems depItems;
        if (vertex.getAnonymousDependencySize() > 0) {
            List<SimpleDoc> data = new ArrayList<>();
            for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
                MaterialItems temp = getAnonymousInput(MaterialItems.class, i);
                if (temp != null && temp.data() != null) {
                    data.addAll(temp.data());
                }
            }
            depItems = new MaterialItems(data);
        }
        else {
            depItems = getNamedIndexInput(MaterialItems.class, 0);
        }
        return depItems;
    }

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        recallConfig.setTriggerCount(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TRIGGER_COUNT, "-1"))));
        recallConfig.setTriggerType(TriggerType.getValue(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TRIGGER_TYPE, "0")))));
        if (processorConfig.containsKey(ConstantsConfig.MULTI_TRIGGER_COUNT)) {
            recallConfig
                .setMultiTriggerCount(parseIntegerMap(processorConfig.get(ConstantsConfig.MULTI_TRIGGER_COUNT)));
        }
        if (processorConfig.containsKey("multiPriority")) {
            recallConfig.setMultiPriority(parseIntegerMap(processorConfig.get("multiPriority")));
        }
        return recallConfig;
    }

    private Map<String, Integer> parseIntegerMap(Object configValue) {
        if (!(configValue instanceof Map)) {
            return null;
        }
        return ((Map<?, ?>) configValue).entrySet()
            .stream()
            .filter(entry -> entry.getKey() != null && entry.getValue() != null)
            .collect(Collectors.toMap(entry -> String.valueOf(entry.getKey()), entry -> parseInteger(entry.getValue()),
                    (left, right) -> right));
    }

    private Integer parseInteger(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return NumberUtil.parseInt(String.valueOf(value));
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        recallConfig = (CommonRecallConfig) config;
        return true;
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.TRIGGER;
    }

    @Override
    protected int doProcess() {
        MaterialItems allItems = getInputData();
        // 合并内容
        List<TriggerItem> allTrigger = allItems.getTriggerItems().stream().sorted((a, b) -> {
            Integer aPriority = getMergePriority(a);
            Integer bPriority = getMergePriority(b);
            Double aScore = (Double) (a.getFieldValue("triggerScore") == null ? 0.0 : a.getFieldValue("triggerScore"));
            Double bScore = (Double) (b.getFieldValue("triggerScore") == null ? 0.0 : b.getFieldValue("triggerScore"));
            if (!Objects.equals(aPriority, bPriority)) {
                return bPriority.compareTo(aPriority);
            }
            return bScore.compareTo(aScore);
        }).collect(Collectors.toList());
        Set<String> deque = new HashSet<>();
        Map<String, Integer> typeCount = new HashMap<>();
        List<TriggerItem> finalTrigger = new ArrayList<>();
        for (TriggerItem trigger : allTrigger) {
            String id = trigger.triggerKey();
            String name = trigger.triggerName();
            if (name != null && !name.isEmpty() && getRecallConfig().getMultiTriggerCount() != null
                    && typeCount.getOrDefault(name, 0) >= getRecallConfig().getMultiTriggerCount()
                        .getOrDefault(name, Integer.MAX_VALUE))
                continue;
            if (deque.contains(id))
                continue;
            finalTrigger.add(trigger);
            deque.add(id);
            if (name != null && !name.isEmpty()) {
                typeCount.put(name, typeCount.getOrDefault(name, 0) + 1);
            }
        }
        if (getRecallConfig().getTriggerCount() != null && getRecallConfig().getTriggerCount() > 0) {
            finalTrigger = finalTrigger.stream()
                .limit(getRecallConfig().getTriggerCount())
                .collect(Collectors.toList());
        }
        // 返回结果
        LogUtil.info("merge recall count:{}", finalTrigger.size());
        MaterialItems emitItem = MaterialItems.fromTriggerItems(finalTrigger);
        return emitOutputData(emitItem, 0, MaterialItems.class, emitItem.getOutputCount());
    }

    private Integer getMergePriority(TriggerItem item) {
        Map<String, Integer> priorityConfig = getRecallConfig().getMultiPriority();
        String triggerName = item.triggerName();
        if (triggerName != null && !triggerName.isEmpty() && priorityConfig != null
                && priorityConfig.containsKey(triggerName)) {
            return priorityConfig.get(triggerName);
        }
        return parsePriority(item.getFieldValue("priority"));
    }

    private Integer parsePriority(Object value) {
        if (value == null) {
            return 0;
        }
        return parseInteger(value);
    }

    @Override
    protected CommonRecallConfig getRecallConfig() {
        return recallConfig;
    }

}
