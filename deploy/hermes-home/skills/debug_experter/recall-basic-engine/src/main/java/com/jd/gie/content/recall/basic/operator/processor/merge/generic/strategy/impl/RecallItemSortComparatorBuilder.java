package com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl;

import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import org.apache.commons.collections4.MapUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * BasicRecallItem 排序比较器构建器，供排序/去重策略复用，避免规则漂移。
 */
final class RecallItemSortComparatorBuilder {

    private RecallItemSortComparatorBuilder() {
    }

    static Comparator<BasicRecallItem> build(Map<String, Object> sortConfig) {
        Object sortFieldsObj = MapUtils.isEmpty(sortConfig) ? null : sortConfig.get("sortFields");
        if (sortFieldsObj instanceof List) {
            List<SortField> fields = new ArrayList<>();
            for (Object obj : (List<?>) sortFieldsObj) {
                if (obj instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> fieldConfig = (Map<String, Object>) obj;
                    String field = (String) fieldConfig.get("field");
                    Object orderObj = fieldConfig.getOrDefault("order", "desc");
                    String order = orderObj instanceof String ? (String) orderObj : "desc";
                    if (field != null) {
                        fields.add(new SortField(field, !"asc".equalsIgnoreCase(order),
                                parseSortValueMapping(fieldConfig)));
                    }
                }
            }
            if (!fields.isEmpty()) {
                return (a, b) -> {
                    for (SortField field : fields) {
                        Object v1 = getFieldValue(a, field.field);
                        Object v2 = getFieldValue(b, field.field);
                        int cmp = field.compare(v1, v2);
                        if (cmp != 0) {
                            return cmp;
                        }
                    }
                    return 0;
                };
            }
        }

        // 默认排序与当前去重默认行为保持一致：matchScore 降序，null 放最后。
        return (a, b) -> compareNullableNumberDesc(a.matchScore(), b.matchScore());
    }

    static Comparator<BasicRecallItem> buildSortStrategyDefault() {
        // CommonSortStrategy 的默认行为仍然是 matchScore 降序。
        return (a, b) -> compareNullableNumberDesc(a.matchScore(), b.matchScore());
    }

    static Map<String, Object> normalizeDedupSortConfig(Map<String, Object> config) {
        if (MapUtils.isEmpty(config)) {
            return Collections.emptyMap();
        }
        Object sortConfig = config.get("sortConfig");
        if (sortConfig instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> normalized = (Map<String, Object>) sortConfig;
            return normalized;
        }
        return Collections.emptyMap();
    }

    private static Object getFieldValue(BasicRecallItem item, String field) {
        BasicRecallItem.FieldResult result = item.getFieldValueStrict(field);
        return result.exists() ? result.value() : null;
    }

    private static Map<String, Integer> parseSortValueMapping(Map<String, Object> fieldConfig) {
        Object sortValueMappingObj = fieldConfig.get("sortValueMapping");
        if (!(sortValueMappingObj instanceof Map)) {
            return Collections.emptyMap();
        }

        Map<String, Integer> mappedValues = new HashMap<>();
        Map<?, ?> mapping = (Map<?, ?>) sortValueMappingObj;
        for (Map.Entry<?, ?> entry : mapping.entrySet()) {
            if (entry.getKey() == null || !(entry.getValue() instanceof Number)) {
                continue;
            }
            mappedValues.put(String.valueOf(entry.getKey()), ((Number) entry.getValue()).intValue());
        }
        return mappedValues;
    }

    private static int compareNullableNumberDesc(Number v1, Number v2) {
        if (v1 == null && v2 == null) {
            return 0;
        }
        if (v1 == null) {
            return 1;
        }
        if (v2 == null) {
            return -1;
        }
        return Double.compare(v2.doubleValue(), v1.doubleValue());
    }

    private static int compareValues(Object v1, Object v2) {
        if (v1 == null || v2 == null) {
            return v1 == v2 ? 0 : (v1 == null ? 1 : -1);
        }
        if (v1 instanceof Number && v2 instanceof Number) {
            return Double.compare(((Number) v1).doubleValue(), ((Number) v2).doubleValue());
        }
        if (v1 instanceof Comparable && v1.getClass().equals(v2.getClass())) {
            @SuppressWarnings("unchecked")
            Comparable<Object> c1 = (Comparable<Object>) v1;
            return c1.compareTo(v2);
        }
        return String.valueOf(v1).compareTo(String.valueOf(v2));
    }

    private static class SortField {

        final String field;

        final boolean descending;

        final Map<String, Integer> sortValueMapping;

        SortField(String field, boolean descending, Map<String, Integer> sortValueMapping) {
            this.field = field;
            this.descending = descending;
            this.sortValueMapping = sortValueMapping;
        }

        int compare(Object v1, Object v2) {
            int cmp = compareByCustomOrder(v1, v2);
            if (cmp == 0) {
                cmp = compareValues(v1, v2);
            }
            return descending ? -cmp : cmp;
        }

        private int compareByCustomOrder(Object v1, Object v2) {
            if (sortValueMapping.isEmpty() || v1 == null || v2 == null) {
                return 0;
            }

            Integer r1 = sortValueMapping.get(String.valueOf(v1));
            Integer r2 = sortValueMapping.get(String.valueOf(v2));
            if (r1 == null || r2 == null) {
                return 0;
            }

            // 映射值按自然顺序比较，再由 order 控制最终方向。
            return Integer.compare(r1, r2);
        }

    }

}
