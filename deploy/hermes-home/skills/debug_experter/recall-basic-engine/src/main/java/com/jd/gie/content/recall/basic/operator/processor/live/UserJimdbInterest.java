package com.jd.gie.content.recall.basic.operator.processor.live;

import com.jd.fastjson.JSON;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.processor.TriggerFetchProcessor;
import com.jd.gie.content.recall.basic.operator.processor.UserBehaviorsFetchProcessor;
import com.jd.gie.content.recall.basic.operator.third.CommonJimDBInvoker;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.config.context.ProcessContext;
import cn.hutool.core.lang.Pair;
import org.apache.avro.generic.GenericData;

import java.util.*;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brTriggerItem;

// 从jimdb中获取用户的长期商品兴趣
public class UserJimdbInterest extends TriggerFetchProcessor {

    public static final Integer ALL_NUM = 50;

    private UserBehaviorsFetchProcessor.UserBehaviorsFilterConfig filterConfig;

    @Override
    protected CommonRecallConfig doInitProcessorConfig(Map<String, Object> processorConfig,
            CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        if (processorConfig.containsKey("behaviorFilterConfig")) {
            filterConfig = JSON.parseObject(JSON.toJSONString(processorConfig.get("behaviorFilterConfig")),
                    UserBehaviorsFetchProcessor.UserBehaviorsFilterConfig.class);
        }
        if (processorConfig.containsKey("multiPriority")) {
            recallConfig.setMultiPriority((Map<String, Integer>) processorConfig.get("multiPriority"));
        }
        recallConfig.setMatchName((String) processorConfig.getOrDefault("matchName", ""));
        recallConfig.setMatchPriority((Integer) processorConfig.getOrDefault("priority", 0));

        return recallConfig;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);
        int allNum = ALL_NUM;
        if (getRecallConfig().getTriggerCount() > 0) {
            allNum = getRecallConfig().getTriggerCount();
        }
        // 计算priority
        List<Pair<Integer, Integer>> countPriorityList = new ArrayList<>();
        if (getRecallConfig().getMultiTriggerCount() != null && getRecallConfig().getMultiPriority() != null) {
            Integer countSum = 0;
            List<Map.Entry<String, Integer>> priorityList = getRecallConfig().getMultiPriority()
                .entrySet()
                .stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .collect(Collectors.toList());
            for (Map.Entry<String, Integer> kv : priorityList) {
                String key = kv.getKey();
                countSum += getRecallConfig().getMultiTriggerCount().getOrDefault(key, 0);
                countPriorityList.add(new Pair<Integer, Integer>(countSum, kv.getValue()));
            }
        }

        CommonJimDBInvoker invoker = getTriggerInvoker(processContext);
        invoker.setType(getRecallConfig().getType());
        invoker.setTimeout(getRecallConfig().getTimeout());
        if (getRecallConfig().getBatchSize() > 0) {
            invoker.setBatchSize(getRecallConfig().getBatchSize());
        }
        invoker.setBizId(processContext.getBizId());
        MatchDocs<SimpleDoc> result = invoker.doInvoke().orElse(MatchDocs.EMPTY_DOCS);
        List<TriggerItem> allItems = result.getData()
            .stream()
            .map(item -> ((TriggerItem) item.getFieldValue(brTriggerItem)))
            .sorted((a, b) -> b.compareTo(a))
            .collect(Collectors.toList());
        List<TriggerItem> finalItems = new ArrayList<>();
        Set<String> deque = new HashSet<>();
        for (TriggerItem item : allItems) {
            String id = item.triggerKey();
            if (deque.contains(id))
                continue;
            if (finalItems.size() >= allNum)
                break;
            Integer priority = getRecallConfig().getMatchPriority();
            for (Pair<Integer, Integer> countPriority : countPriorityList) {
                if (finalItems.size() < countPriority.getKey()) {
                    priority = countPriority.getValue();
                    break;
                }
            }
            Map<String, Object> source = new HashMap<>();
            source.put("priority", priority);
            item.source(source);
            item.triggerName(getRecallConfig().getMatchName());
            deque.add(id);
            finalItems.add(item);
        }

        LogUtil.info("recall count:{}", finalItems.size());
        MaterialItems emitItem = MaterialItems.fromTriggerItems(finalItems);
        return emitOutputData(emitItem, 0, MaterialItems.class, emitItem.getOutputCount());
    }

}
