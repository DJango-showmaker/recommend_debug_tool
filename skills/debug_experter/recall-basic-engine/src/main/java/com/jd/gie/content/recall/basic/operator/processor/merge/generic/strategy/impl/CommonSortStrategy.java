package com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl;

import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.MergerStrategy;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.StrategyType;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.util.MergeStrategyErrorReporter;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.*;

/**
 * 通用排序策略 输入：待排序列表 输出：排序后的列表
 * <p>
 * 支持三种配置方式（优先级从高到低）： 1. 复杂排序配置 (sortConfig: {sortFields, branchField, branchPriority}) -
 * 从 Config 中获取 2. 默认按 matchScore 降序
 * <p>
 * sortFields 中的字段支持 sortValueMapping 配置，可用于字符串枚举值映射后排序，如 s=1, a=2, b=3, c=4。
 *
 * @author recall-basic-engine
 */
public class CommonSortStrategy implements MergerStrategy {

    private static final String SORT_CONFIG_PARAM = "sortConfig";

    private final String branchField;

    private final Map<String, Integer> branchPriorities;

    private final Comparator<BasicRecallItem> itemComparator;

    private final Set<String> statisticFields;

    public CommonSortStrategy(Map<String, Object> config) {
        Map<String, Object> sortConfig = parseSortConfig(config);
        this.branchField = (String) sortConfig.get("branchField");
        this.branchPriorities = parseBranchPriorities(sortConfig);
        this.itemComparator = hasSortFields(sortConfig) ? RecallItemSortComparatorBuilder.build(sortConfig)
                : RecallItemSortComparatorBuilder.buildSortStrategyDefault();
        this.statisticFields = collectStatisticFields(sortConfig);
    }

    @Override
    public List<BasicRecallItem> execute(List<BasicRecallItem> items, ProcessContext context) {
        if (CollectionUtils.isEmpty(items)) {
            return items;
        }

        // 字段存在性统计
        Map<String, Integer> fieldExistsCount = new HashMap<>();
        Map<String, Integer> fieldMissingCount = new HashMap<>();
        // 收集所有排序字段
        Set<String> allFields = new HashSet<>(statisticFields);
        if (StringUtils.isNotBlank(branchField)) {
            allFields.add(branchField);
        }
        for (String field : allFields) {
            fieldExistsCount.put(field, 0);
            fieldMissingCount.put(field, 0);
        }

        // 统计branchField存在情况
        if (StringUtils.isNotBlank(branchField)) {
            for (BasicRecallItem item : items) {
                BasicRecallItem.FieldResult fieldResult = item.getFieldValueStrict(branchField);
                if (fieldResult.exists()) {
                    fieldExistsCount.put(branchField, fieldExistsCount.get(branchField) + 1);
                }
                else {
                    fieldMissingCount.put(branchField, fieldMissingCount.get(branchField) + 1);
                }
            }
        }

        List<BasicRecallItem> result;
        if (StringUtils.isNotBlank(branchField)) {
            result = sortWithBranch(items);
        }
        else {
            result = sortWithoutBranch(items);
        }

        // 上报字段统计信息
        for (String field : allFields) {
            int exists = fieldExistsCount.getOrDefault(field, 0);
            int missing = fieldMissingCount.getOrDefault(field, 0);
            MergeStrategyErrorReporter.reportFieldStatistics("sort", field, exists, missing);
        }

        return result;
    }

    @Override
    public StrategyType getType() {
        return StrategyType.SORT;
    }

    private List<BasicRecallItem> sortWithBranch(List<BasicRecallItem> items) {
        // 1. 分组
        Map<Object, List<BasicRecallItem>> branchGroups = new LinkedHashMap<>();
        for (BasicRecallItem item : items) {
            BasicRecallItem.FieldResult fieldResult = item.getFieldValueStrict(branchField);
            // 字段不存在时,当做null处理
            Object branchValue = fieldResult.exists() ? fieldResult.value() : null;
            branchGroups.computeIfAbsent(branchValue, k -> new ArrayList<>()).add(item);
        }

        // 2. 组内排序
        for (List<BasicRecallItem> group : branchGroups.values()) {
            group.sort(itemComparator);
        }

        // 3. 按分支优先级合并
        List<BasicRecallItem> result = new ArrayList<>(items.size());
        if (MapUtils.isNotEmpty(branchPriorities)) {
            List<Map.Entry<Object, List<BasicRecallItem>>> branches = new ArrayList<>(branchGroups.entrySet());
            branches.sort((e1, e2) -> {
                int p1 = branchPriorities.getOrDefault(String.valueOf(e1.getKey()), Integer.MAX_VALUE);
                int p2 = branchPriorities.getOrDefault(String.valueOf(e2.getKey()), Integer.MAX_VALUE);
                return Integer.compare(p1, p2);
            });
            for (Map.Entry<Object, List<BasicRecallItem>> entry : branches) {
                result.addAll(entry.getValue());
            }
        }
        else {
            for (List<BasicRecallItem> group : branchGroups.values()) {
                result.addAll(group);
            }
        }
        return result;
    }

    private List<BasicRecallItem> sortWithoutBranch(List<BasicRecallItem> items) {
        List<BasicRecallItem> result = new ArrayList<>(items);
        result.sort(itemComparator);
        return result;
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

    private Map<String, Integer> parseBranchPriorities(Map<String, Object> sortConfig) {
        Object val = sortConfig.get("branchPriority");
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
