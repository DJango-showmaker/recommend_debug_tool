package com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl;

import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.MergerStrategy;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.StrategyType;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.util.MergeStrategyErrorReporter;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.framework.common.config.context.ProcessContext;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 用于直播场域的排序 使用trigger的优先级 + 召回分支的优先级 来作为排序的主要因素
 */
public class DoublePrioritySortStrategy implements MergerStrategy {

    private static final String SORT_CONFIG_PARAM = "sortConfig";

    private final String branchField;

    private final Map<String, Integer> branchPriorities;

    private final Comparator<BasicRecallItem> itemComparator;

    private final Set<String> statisticFields;

    private Map<String, Integer> triggerPriorities;

    private final String TRIGGER_PRIORITY = "trigger_priority";

    private final String BRANCH_PRIORITY = "branch_priority";

    private final String BRANCH_FIELD = "branchField";

    public DoublePrioritySortStrategy(Map<String, Object> config) {
        Map<String, Object> sortConfig = parseSortConfig(config);
        this.branchField = (String) sortConfig.get(BRANCH_FIELD);
        this.branchPriorities = parsePriorities(sortConfig, BRANCH_PRIORITY);
        this.triggerPriorities = parsePriorities(sortConfig, TRIGGER_PRIORITY);
        this.itemComparator = hasSortFields(sortConfig) ? RecallItemSortComparatorBuilder.build(sortConfig)
                : RecallItemSortComparatorBuilder.buildSortStrategyDefault();
        this.statisticFields = collectStatisticFields(sortConfig);
    }

    @Override
    public List<BasicRecallItem> execute(List<BasicRecallItem> items, ProcessContext context) {
        if (CollectionUtils.isEmpty(items) || branchField == null) {
            return items;
        }

        // 配置trigger优先级：优先使用trigger有优先级，没有则依赖分支配置
        for (BasicRecallItem item : items) {
            Integer priority = 0;
            if (item.triggerItem() != null && item.triggerItem().getFieldValue("priority") != null) {
                priority = (Integer) item.triggerItem().getFieldValue("priority");
            }
            if (item.getFieldValueStrict(branchField).exists() && triggerPriorities != null) {
                String branch = (String) item.getFieldValueStrict(branchField).value();
                if (triggerPriorities.containsKey(branch)) {
                    priority = triggerPriorities.get(branch);
                }
            }
            item.setFieldValue(TRIGGER_PRIORITY, priority);
        }

        // 配置分支优先级
        for (BasicRecallItem item : items) {
            Integer priority = 0;
            if (item.getFieldValueStrict(branchField).exists() && branchPriorities != null) {
                String branch = (String) item.getFieldValueStrict(branchField).value();
                if (branchPriorities.containsKey(branch)) {
                    priority = branchPriorities.get(branch);
                }
            }
            item.setFieldValue(BRANCH_PRIORITY, priority);
        }

        // 字段存在性统计
        Map<String, Integer> fieldExistsCount = new HashMap<>();
        Map<String, Integer> fieldMissingCount = new HashMap<>();
        // 收集所有排序字段
        Set<String> allFields = new HashSet<>();
        allFields.add(branchField);
        allFields.add(TRIGGER_PRIORITY);
        allFields.add(BRANCH_PRIORITY);
        for (String field : allFields) {
            fieldExistsCount.put(field, 0);
            fieldMissingCount.put(field, 0);
        }
        // 统计属性存在情况
        for (BasicRecallItem item : items) {
            for (String field : allFields) {
                if (item.getFieldValue(field) == null) {
                    fieldMissingCount.put(field, fieldMissingCount.get(field) + 1);
                }
                else {
                    fieldExistsCount.put(field, fieldExistsCount.get(field) + 1);
                }
            }
        }
        // 上报字段统计信息
        for (String field : allFields) {
            int exists = fieldExistsCount.getOrDefault(field, 0);
            int missing = fieldMissingCount.getOrDefault(field, 0);
            MergeStrategyErrorReporter.reportFieldStatistics("sort", field, exists, missing);
        }

        items.sort(itemComparator);

        return items;
    }

    @Override
    public StrategyType getType() {
        return StrategyType.SORT;
    }

    private Set<String> collectStatisticFields(Map<String, Object> sortConfig) {
        Set<String> fields = new HashSet<>();
        Object sortFieldsObj = sortConfig.get("sortFields");
        if (sortFieldsObj instanceof List) {
            for (Object obj : (List<?>) sortFieldsObj) {
                if (obj instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> map = (Map<String, Object>) obj;
                    String field = (String) map.get("field");
                    if (field != null) {
                        fields.add(field);
                    }
                }
            }
        }
        return fields;
    }

    private boolean hasSortFields(Map<String, Object> sortConfig) {
        Object sortFieldsObj = sortConfig.get("sortFields");
        return sortFieldsObj instanceof List && !((List<?>) sortFieldsObj).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseSortConfig(Map<String, Object> config) {
        if (MapUtils.isEmpty(config)) {
            return Collections.emptyMap();
        }
        Object val = config.get(SORT_CONFIG_PARAM);
        return (val instanceof Map) ? (Map<String, Object>) val : Collections.emptyMap();
    }

    private Map<String, Integer> parsePriorities(Map<String, Object> sortConfig, String key) {
        Object val = sortConfig.get(key);
        if (val instanceof Map) {
            Map<?, ?> map = (Map<?, ?>) val;
            Map<String, Integer> result = new HashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getValue() instanceof Number) {
                    result.put(String.valueOf(entry.getKey()), ((Number) entry.getValue()).intValue());
                }
            }
            return result;
        }
        return Collections.emptyMap();
    }

}
