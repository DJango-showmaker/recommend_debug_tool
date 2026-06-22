package com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl;

import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.MergerStrategy;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.StrategyType;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.framework.common.config.context.ProcessContext;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.util.MergeStrategyErrorReporter;

/**
 * 通用配额策略 输入：符合条件的列表 输出：应用配额后的列表
 *
 * 支持配置方式： quotaConfig - 从 Config 中获取: [ {"dim": "字段名" or ["字段1", "字段2"], "limit": 数量} ]
 * 注意：不再支持 "total" 维度，如需总量控制请由处理器外层或专门的总量策略处理。
 *
 * @author recall-basic-engine
 */
public class CommonQuotaStrategy implements MergerStrategy {

    private static final String QUOTA_CONFIG_PARAM = "quotaConfig";

    private final List<ParsedQuotaRule> rules;

    public CommonQuotaStrategy(Map<String, Object> config) {
        this.rules = parseQuotaRules(config);
    }

    @Override
    public List<BasicRecallItem> execute(List<BasicRecallItem> items, ProcessContext context) {
        if (CollectionUtils.isEmpty(items) || CollectionUtils.isEmpty(rules)) {
            return items;
        }

        // 字段存在性统计
        Map<String, Integer> fieldExistsCount = new HashMap<>();
        Map<String, Integer> fieldMissingCount = new HashMap<>();
        // 收集所有维度字段
        Set<String> allDimensions = new HashSet<>();
        for (ParsedQuotaRule rule : rules) {
            allDimensions.addAll(rule.dimensions);
        }
        for (String dim : allDimensions) {
            fieldExistsCount.put(dim, 0);
            fieldMissingCount.put(dim, 0);
        }

        // 统计字段存在情况
        for (BasicRecallItem item : items) {
            for (String dim : allDimensions) {
                BasicRecallItem.FieldResult fieldResult = item.getFieldValueStrict(dim);
                if (fieldResult.exists()) {
                    fieldExistsCount.put(dim, fieldExistsCount.get(dim) + 1);
                }
                else {
                    fieldMissingCount.put(dim, fieldMissingCount.get(dim) + 1);
                }
            }
        }

        List<BasicRecallItem> result = new ArrayList<>(items.size());
        // 计数器缓存：key 为 "维度组合:值组合"
        Map<String, Integer> counts = new HashMap<>();

        for (BasicRecallItem item : items) {
            boolean pass = passQuota(item, counts);
            if (pass) {
                result.add(item);
            }
        }

        // 上报字段统计信息
        for (String dim : allDimensions) {
            int exists = fieldExistsCount.getOrDefault(dim, 0);
            int missing = fieldMissingCount.getOrDefault(dim, 0);
            MergeStrategyErrorReporter.reportFieldStatistics("quota", dim, exists, missing);
        }

        return result;
    }

    @Override
    public StrategyType getType() {
        return StrategyType.QUOTA;
    }

    private boolean passQuota(BasicRecallItem item, Map<String, Integer> counts) {
        if (item == null) {
            return false;
        }

        // 1. 预检查所有规则（不更新计数）
        for (ParsedQuotaRule rule : rules) {
            String dimVal = getDimensionValue(item, rule.dimensions);
            if (dimVal == null) {
                continue;
            }
            String cacheKey = rule.ruleId + ":" + dimVal;

            int limit = rule.getLimit(dimVal);
            if (counts.getOrDefault(cacheKey, 0) >= limit) {
                return false;
            }
        }

        // 2. 所有规则通过，更新计数
        for (ParsedQuotaRule rule : rules) {
            String dimVal = getDimensionValue(item, rule.dimensions);
            if (dimVal == null) {
                continue;
            }
            String cacheKey = rule.ruleId + ":" + dimVal;
            counts.merge(cacheKey, 1, Integer::sum);
        }

        return true;
    }

    private String getDimensionValue(BasicRecallItem item, List<String> dimensions) {
        if (CollectionUtils.isEmpty(dimensions)) {
            return null;
        }
        if (dimensions.size() == 1) {
            String dim = dimensions.get(0);
            BasicRecallItem.FieldResult result = item.getFieldValueStrict(dim);
            if (!result.exists() || result.value() == null) {
                return null;
            }
            return String.valueOf(result.value());
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < dimensions.size(); i++) {
            if (i > 0) {
                sb.append("_");
            }
            String dim = dimensions.get(i);
            BasicRecallItem.FieldResult result = item.getFieldValueStrict(dim);
            if (!result.exists() || result.value() == null) {
                return null;
            }
            sb.append(String.valueOf(result.value()));
        }
        return sb.toString();
    }

    private List<ParsedQuotaRule> parseQuotaRules(Map<String, Object> config) {
        if (MapUtils.isEmpty(config)) {
            return Collections.emptyList();
        }
        Object val = config.get(QUOTA_CONFIG_PARAM);
        if (!(val instanceof List)) {
            return Collections.emptyList();
        }

        List<ParsedQuotaRule> result = new ArrayList<>();
        for (Object obj : (List<?>) val) {
            if (obj instanceof Map) {
                Map<?, ?> map = (Map<?, ?>) obj;
                Object dimObj = map.get("dim");
                List<String> dims = new ArrayList<>();

                if (dimObj instanceof String) {
                    if (StringUtils.isNotBlank((String) dimObj)) {
                        dims.add((String) dimObj);
                    }
                }
                else if (dimObj instanceof List) {
                    for (Object d : (List<?>) dimObj) {
                        if (d instanceof String && StringUtils.isNotBlank((String) d)) {
                            dims.add((String) d);
                        }
                    }
                }

                // 过滤掉不再支持的 total 维度或空维度
                if (CollectionUtils.isEmpty(dims) || (dims.size() == 1 && "total".equalsIgnoreCase(dims.get(0)))) {
                    continue;
                }
                result.add(new ParsedQuotaRule(dims, map.get("limit")));
            }
        }
        return result;
    }

    private static class ParsedQuotaRule {

        final List<String> dimensions;

        // 用于缓存区分不同规则的ID (例如 dimensions join)
        final String ruleId;

        final Integer defaultLimit;

        final Map<String, Integer> valueLimits;

        ParsedQuotaRule(List<String> dimensions, Object limitObj) {
            this.dimensions = dimensions;
            this.ruleId = String.join("_", dimensions);

            if (limitObj instanceof Number) {
                this.defaultLimit = ((Number) limitObj).intValue();
                this.valueLimits = null;
            }
            else if (limitObj instanceof Map) {
                this.defaultLimit = Integer.MAX_VALUE;
                Map<?, ?> map = (Map<?, ?>) limitObj;
                this.valueLimits = new HashMap<>();
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    if (entry.getValue() instanceof Number) {
                        // 注意：这里Map的key对应的应该是 组合后的value值
                        this.valueLimits.put(String.valueOf(entry.getKey()), ((Number) entry.getValue()).intValue());
                    }
                }
            }
            else {
                this.defaultLimit = Integer.MAX_VALUE;
                this.valueLimits = null;
            }
        }

        int getLimit(String value) {
            if (valueLimits != null) {
                return valueLimits.getOrDefault(value, Integer.MAX_VALUE);
            }
            return defaultLimit;
        }

    }

}
