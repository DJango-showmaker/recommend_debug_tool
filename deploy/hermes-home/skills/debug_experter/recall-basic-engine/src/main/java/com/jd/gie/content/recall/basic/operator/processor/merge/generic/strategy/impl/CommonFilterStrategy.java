package com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl;

import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.FilterCondition;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.FilterOp;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.MergerStrategy;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.StrategyType;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.framework.common.config.context.ProcessContext;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;

import java.util.*;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.util.MergeStrategyErrorReporter;

/**
 * 通用过滤策略 输入：全量列表 输出：符合条件的列表
 *
 * 支持两种配置方式（优先级从高到低）： 1. 过滤配置列表 (filterConfig) - 从 Config 中获取，支持11个操作符，多条件AND 2. 默认全部通过
 *
 * @author recall-basic-engine
 */
public class CommonFilterStrategy implements MergerStrategy {

    private static final String FILTER_CONFIG_PARAM = "filterConfig";

    private final List<CompiledCondition> compiledConditions;

    public CommonFilterStrategy(Map<String, Object> config) {
        this.compiledConditions = compileConditions(config);
    }

    @Override
    public List<BasicRecallItem> execute(List<BasicRecallItem> items, ProcessContext context) {
        if (CollectionUtils.isEmpty(items)) {
            return items;
        }

        if (CollectionUtils.isEmpty(compiledConditions)) {
            return items;
        }

        // 字段存在性统计
        Map<String, Integer> fieldExistsCount = new HashMap<>();
        Map<String, Integer> fieldMissingCount = new HashMap<>();
        // 收集所有过滤字段
        Set<String> allFields = new HashSet<>();
        for (CompiledCondition condition : compiledConditions) {
            allFields.add(condition.field);
        }
        for (String field : allFields) {
            fieldExistsCount.put(field, 0);
            fieldMissingCount.put(field, 0);
        }

        // 统计字段存在情况
        for (BasicRecallItem item : items) {
            for (String field : allFields) {
                BasicRecallItem.FieldResult fieldResult = item.getFieldValueStrict(field);
                if (fieldResult.exists()) {
                    fieldExistsCount.put(field, fieldExistsCount.get(field) + 1);
                }
                else {
                    fieldMissingCount.put(field, fieldMissingCount.get(field) + 1);
                }
            }
        }

        List<BasicRecallItem> result = new ArrayList<>(items.size());
        for (BasicRecallItem item : items) {
            boolean pass = pass(item);
            if (pass) {
                result.add(item);
            }
        }

        // 上报字段统计信息
        for (String field : allFields) {
            int exists = fieldExistsCount.getOrDefault(field, 0);
            int missing = fieldMissingCount.getOrDefault(field, 0);
            MergeStrategyErrorReporter.reportFieldStatistics("filter", field, exists, missing);
        }

        return result;
    }

    @Override
    public StrategyType getType() {
        return StrategyType.FILTER;
    }

    /**
     * 判断某项是否通过过滤
     */
    private boolean pass(BasicRecallItem item) {
        if (item == null) {
            return false;
        }

        for (CompiledCondition condition : compiledConditions) {
            if (!condition.evaluate(item)) {
                return false;
            }
        }
        return true;
    }

    private List<CompiledCondition> compileConditions(Map<String, Object> config) {
        if (MapUtils.isEmpty(config)) {
            return Collections.emptyList();
        }

        List<CompiledCondition> result = new ArrayList<>();

        // 1. filterConfig (支持复杂条件)
        Object configVal = config.get(FILTER_CONFIG_PARAM);
        if (configVal instanceof List) {
            for (Object item : (List<?>) configVal) {
                if (item instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> map = (Map<String, Object>) item;
                    FilterCondition cond = parseCondition(map);
                    if (cond != null) {
                        result.add(new CompiledCondition(cond));
                    }
                }
            }
        }

        return result;
    }

    private FilterCondition parseCondition(Map<String, Object> map) {
        String field = (String) map.get("field");
        String opStr = (String) map.get("op");
        Object value = map.get("value");

        if (field == null || opStr == null) {
            return null;
        }

        FilterOp op = FilterOp.fromCode(opStr);
        if (op == null) {
            return null;
        }

        return new FilterCondition(field, op, value);
    }

    /**
     * 预编译后的过滤条件，提高匹配性能
     */
    private static class CompiledCondition {

        private final String field;

        private final FilterOp op;

        private final Object expectedValue;

        private final Set<Object> inSet; // 针对 IN/NOT_IN 优化

        private final List<Object> range; // 针对 BETWEEN 优化

        public CompiledCondition(FilterCondition condition) {
            this.field = condition.getField();
            this.op = condition.getOp();
            this.expectedValue = condition.getValue();

            // 预处理集合 (IN/NOT_IN)
            if ((op == FilterOp.IN || op == FilterOp.NOT_IN) && expectedValue instanceof Collection) {
                this.inSet = new HashSet<>((Collection<?>) expectedValue);
            }
            else {
                this.inSet = null;
            }

            // 预处理区间 (BETWEEN)
            if (op == FilterOp.BETWEEN && expectedValue instanceof Collection) {
                List<Object> list = new ArrayList<>((Collection<?>) expectedValue);
                this.range = list.size() == 2 ? list : null;
            }
            else {
                this.range = null;
            }
        }

        public boolean evaluate(BasicRecallItem item) {
            BasicRecallItem.FieldResult result = item.getFieldValueStrict(field);
            // 字段不存在时,当做null处理
            Object actualValue = result.exists() ? result.value() : null;
            switch (op) {
                case EQ:
                    return Objects.equals(actualValue, expectedValue);
                case NEQ:
                    return !Objects.equals(actualValue, expectedValue);
                case GT:
                    return compare(actualValue, expectedValue) > 0;
                case GTE:
                    return compare(actualValue, expectedValue) >= 0;
                case LT:
                    return compare(actualValue, expectedValue) < 0;
                case LTE:
                    return compare(actualValue, expectedValue) <= 0;
                case IN:
                    return inSet != null ? inSet.contains(actualValue) : Objects.equals(actualValue, expectedValue);
                case NOT_IN:
                    return inSet != null ? !inSet.contains(actualValue) : !Objects.equals(actualValue, expectedValue);
                case IS_NULL:
                    return actualValue == null;
                case NOT_NULL:
                    return actualValue != null;
                case BETWEEN:
                    return between(actualValue);
                default:
                    return true;
            }
        }

        private int compare(Object a, Object b) {
            if (a == null || b == null) {
                return a == b ? 0 : (a == null ? -1 : 1);
            }

            // 数字比较
            if (a instanceof Number && b instanceof Number) {
                double d1 = ((Number) a).doubleValue();
                double d2 = ((Number) b).doubleValue();
                return Double.compare(d1, d2);
            }

            // Comparable比较
            if (a instanceof Comparable && a.getClass().equals(b.getClass())) {
                @SuppressWarnings("unchecked")
                Comparable<Object> c1 = (Comparable<Object>) a;
                return c1.compareTo(b);
            }

            // 字符串比较
            return a.toString().compareTo(b.toString());
        }

        private boolean between(Object val) {
            if (val == null || range == null) {
                return false;
            }
            return compare(val, range.get(0)) >= 0 && compare(val, range.get(1)) <= 0;
        }

    }

}
