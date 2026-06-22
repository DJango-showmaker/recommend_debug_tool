package com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl;

import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.MergerStrategy;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.StrategyType;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.framework.common.config.context.ContextHolder;
import com.jd.gie.framework.common.config.context.ProcessContext;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;

import java.lang.reflect.Array;
import java.util.*;
import java.util.stream.Stream;

/**
 * 从 ProcessContext 的多维过滤集合中读取指定维度，并按 item 字段做 include/exclude 过滤。
 */
public class ContextSetFilterStrategy implements MergerStrategy {

    private static final String DIMENSION_PARAM = "dimension";

    private static final String FIELD_PARAM = "field";

    private static final String MODE_PARAM = "mode";

    private static final String MODE_EXCLUDE = "exclude";

    private static final String MODE_INCLUDE = "include";

    private final String dimension;

    private final String field;

    private final String mode;

    public ContextSetFilterStrategy(Map<String, Object> config) {
        this.dimension = config == null ? null : Objects.toString(config.get(DIMENSION_PARAM), null);
        this.field = config == null ? null : Objects.toString(config.get(FIELD_PARAM), null);
        this.mode = config == null ? MODE_EXCLUDE : Objects.toString(config.get(MODE_PARAM), MODE_EXCLUDE);
    }

    @Override
    public List<BasicRecallItem> execute(List<BasicRecallItem> items, ProcessContext context) {
        if (CollectionUtils.isEmpty(items) || context == null || dimension == null || field == null) {
            return items;
        }

        Set<String> filterValues = getMergedFilterValues(context, dimension);
        if (CollectionUtils.isEmpty(filterValues)) {
            return items;
        }

        boolean includeMode = MODE_INCLUDE.equalsIgnoreCase(mode);
        List<BasicRecallItem> result = new ArrayList<>(items.size());
        for (BasicRecallItem item : items) {
            boolean matched = matchField(item, field, filterValues);
            if ((includeMode && matched) || (!includeMode && !matched)) {
                result.add(item);
            }
        }
        return result;
    }

    @Override
    public StrategyType getType() {
        return StrategyType.FILTER;
    }

    @SuppressWarnings("unchecked")
    private Set<String> getMergedFilterValues(ProcessContext context, String targetDimension) {
        Map<String, ContextHolder<Object>> contextData = context.getContextData();
        if (MapUtils.isEmpty(contextData)) {
            return Collections.emptySet();
        }
        ContextHolder<Object> holder = contextData.get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY);
        if (holder == null || !(holder.getValue() instanceof Map)) {
            return Collections.emptySet();
        }

        Map<String, Map<String, Set<String>>> multiDimFilters = (Map<String, Map<String, Set<String>>>) holder
            .getValue();
        Map<String, Set<String>> dimFilters = multiDimFilters.get(targetDimension);
        if (MapUtils.isEmpty(dimFilters)) {
            return Collections.emptySet();
        }

        Set<String> merged = new HashSet<>();
        for (Set<String> values : dimFilters.values()) {
            if (!CollectionUtils.isEmpty(values)) {
                merged.addAll(values);
            }
        }
        return merged;
    }

    private boolean matchField(BasicRecallItem item, String fieldName, Set<String> filterValues) {
        if (item == null || CollectionUtils.isEmpty(filterValues)) {
            return false;
        }
        BasicRecallItem.FieldResult fieldResult = item.getFieldValueStrict(fieldName);
        if (!fieldResult.exists() || fieldResult.value() == null) {
            return false;
        }
        return resolveFieldValues(fieldResult.value()).anyMatch(filterValues::contains);
    }

    private Stream<String> resolveFieldValues(Object fieldValue) {
        Stream<String> valueStream;
        if (fieldValue instanceof Collection<?>) {
            valueStream = ((Collection<?>) fieldValue).stream().filter(Objects::nonNull).map(String::valueOf);
        }
        else if (fieldValue instanceof String) {
            valueStream = Arrays.stream(((String) fieldValue).split("-"));
        }
        else if (fieldValue.getClass().isArray()) {
            int len = Array.getLength(fieldValue);
            List<String> values = new ArrayList<>(len);
            for (int i = 0; i < len; i++) {
                Object element = Array.get(fieldValue, i);
                if (element != null) {
                    values.add(String.valueOf(element));
                }
            }
            valueStream = values.stream();
        }
        else {
            valueStream = Stream.of(String.valueOf(fieldValue));
        }
        return valueStream.map(String::trim).filter(str -> !str.isEmpty());
    }

}
