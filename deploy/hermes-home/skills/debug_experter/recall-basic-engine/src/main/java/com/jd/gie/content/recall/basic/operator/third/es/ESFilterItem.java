package com.jd.gie.content.recall.basic.operator.third.es;

import cn.hutool.core.util.StrUtil;
import com.jd.gie.content.recall.basic.operator.third.es.queryutils.EsCriteria;
import com.jd.gie.content.recall.basic.operator.third.es.queryutils.EsOperationType;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.elasticsearch.index.query.QueryBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * ES搜索条件配置项 重构后使用新的EsCriteria和EsOperationType工具
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Slf4j
public class ESFilterItem {

    private static final String TIMESTAMP_PREFIX = "$timestamp";

    /**
     * 操作符类型（使用新的EsOperationType）
     */
    private EsOperationType operationType;

    /**
     * 操作值String（具体的查询参数，从请求中获取后填充到这里）
     */
    private String operationValue;

    /**
     * 搜索字段名（ES中的字段名）
     */
    private String esFieldName;

    /**
     * 请求字段名（在请求参数extRecallParam中的字段名）
     */
    private String requestFieldName;

    /**
     * 是否必需（如果为true，当请求中没有该字段时会抛出异常）
     */
    private boolean required = false;

    /**
     * 默认值（当请求中没有该字段时使用）
     */
    private String defaultValue;

    /**
     * 分组号，用于组内AND，组间OR的符合查询
     */
    private String group;

    /**
     * 构建EsCriteria查询条件
     * @return EsCriteria对象，如果无有效值则返回null
     */
    public EsCriteria buildCriteria() {
        String valueToUse = operationValue != null ? operationValue : defaultValue;
        if (StringUtils.isBlank(valueToUse)) {
            return null;
        }

        // 根据操作类型构建不同的EsCriteria
        switch (operationType) {
            case EQ:
                return EsCriteria.eq(esFieldName, validateAndConvertSingleValue(valueToUse));
            case IN:
                List<Object> inValues = validateAndConvertListValues(valueToUse);
                return inValues.isEmpty() ? null : EsCriteria.in(esFieldName, inValues);
            case NOT_IN:
                List<Object> notInValues = validateAndConvertListValues(valueToUse);
                return notInValues.isEmpty() ? null : EsCriteria.notIn(esFieldName, notInValues);
            case GT:
                Object gtValue = validateAndConvertNumericValue(valueToUse);
                return gtValue != null ? EsCriteria.gt(esFieldName, gtValue) : null;
            case GTE:
                Object gteValue = validateAndConvertNumericValue(valueToUse);
                return gteValue != null ? EsCriteria.gte(esFieldName, gteValue) : null;
            case LT:
                Object ltValue = validateAndConvertNumericValue(valueToUse);
                return ltValue != null ? EsCriteria.lt(esFieldName, ltValue) : null;
            case LTE:
                Object lteValue = validateAndConvertNumericValue(valueToUse);
                return lteValue != null ? EsCriteria.lte(esFieldName, lteValue) : null;
            case BETWEEN:
                return buildBetweenCriteria(valueToUse);
            case MATCH:
                return EsCriteria.match(esFieldName, valueToUse.trim());
            case MATCH_IN:
                List<Object> matchInValues = validateAndConvertListValues(valueToUse);
                return matchInValues.isEmpty() ? null : EsCriteria.matchIn(esFieldName, matchInValues);
            case MATCH_NOT_IN:
                List<Object> matchNotInValues = validateAndConvertListValues(valueToUse);
                return matchNotInValues.isEmpty() ? null : EsCriteria.matchNotIn(esFieldName, matchNotInValues);
            case MATCH_PHRASE_EQ:
                return EsCriteria.matchPhraseEq(esFieldName, valueToUse.trim());
            case MATCH_PHRASE_IN:
                List<Object> matchPhraseInValues = validateAndConvertListValues(valueToUse);
                return matchPhraseInValues.isEmpty() ? null
                        : EsCriteria.matchPhraseIn(esFieldName, matchPhraseInValues);
            case MATCH_PHRASE_NOT_IN:
                List<Object> matchPhraseNotInValues = validateAndConvertListValues(valueToUse);
                return matchPhraseNotInValues.isEmpty() ? null
                        : EsCriteria.matchPhraseNotIn(esFieldName, matchPhraseNotInValues);
            default:
                throw new IllegalArgumentException("Unsupported operation type: " + operationType);
        }
    }

    /**
     * 构建QueryBuilder（用于向后兼容）
     * @return QueryBuilder对象
     */
    public QueryBuilder buildQuery() {
        EsCriteria criteria = buildCriteria();
        return criteria != null ? criteria.getOperation().buildQuery(criteria) : null;
    }

    /**
     * 检查是否有有效值
     */
    public boolean hasValidValue() {
        return operationValue != null || defaultValue != null;
    }

    /**
     * 校验并转换单个值
     */
    private Object validateAndConvertSingleValue(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        return value.trim();
    }

    /**
     * 校验并转换数值类型
     */
    private Object validateAndConvertNumericValue(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        if (!NumberUtils.isCreatable(value)) {
            throw new IllegalArgumentException("Numeric operation requires numeric value, got: " + value);
        }
        return NumberUtils.createNumber(value);
    }

    /**
     * 校验并转换列表值
     */
    private List<Object> validateAndConvertListValues(String value) {
        if (StringUtils.isBlank(value)) {
            return Collections.emptyList();
        }
        List<String> stringList = StrUtil.split(value, ",", true, true);
        return new ArrayList<>(stringList);
    }

    /**
     * 构建BETWEEN查询条件
     */
    private EsCriteria buildBetweenCriteria(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        // 支持格式: "min,max" 或 "min," 或 ",max"
        String[] parts = value.split(",", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("BETWEEN operation requires format 'min,max', got: " + value);
        }

        Object min = StringUtils.isNotBlank(parts[0]) ? NumberUtils.createNumber(parts[0]) : null;
        Object max = StringUtils.isNotBlank(parts[1]) ? NumberUtils.createNumber(parts[1]) : null;

        if (min != null && max != null) {
            return EsCriteria.between(esFieldName, min, max);
        }
        else if (min != null) {
            return EsCriteria.gte(esFieldName, min);
        }
        else if (max != null) {
            return EsCriteria.lte(esFieldName, max);
        }
        else {
            return null;
        }
    }

    /**
     * 从ProcessContext创建ESFilterItem实例
     * @param template 模板ESFilterItem（包含配置信息）
     * @param processContext 处理上下文
     * @return 填充了运行时值的ESFilterItem实例
     * @throws IllegalArgumentException 当必需字段缺失时
     */
    public static ESFilterItem fromProcessContext(ESFilterItem template, ProcessContext processContext) {
        if (template == null) {
            return null;
        }

        try {
            // 确定最终使用的值
            String finalValue = null;
            String defaultValue = template.getDefaultValue();
            String runtimeDefaultValue = defaultValue;

            // 如果requestFieldName为空，直接使用默认值，避免不必要的getValueFromProcessContext调用
            if (StringUtils.isBlank(template.getRequestFieldName())) {
                finalValue = processDefaultValue(defaultValue);
            }
            else {
                // 从请求中获取值
                Opt16<Object> requestValue = ProcessContextUtil.getValueFromProcessContext(processContext,
                        template.getRequestFieldName());

                if (requestValue.isPresent()) {
                    Object value = requestValue.get();
                    if (isDynamicTimeDefaultValue(defaultValue)) {
                        if (shouldApplyDynamicTimeFilter(value)) {
                            finalValue = processDefaultValue(defaultValue);
                            runtimeDefaultValue = null;
                        }
                        else {
                            finalValue = null;
                            runtimeDefaultValue = null;
                        }
                    }
                    else if (value instanceof com.alibaba.fastjson.JSONArray || value instanceof java.util.ArrayList) {
                        List<?> list = (List<?>) value;
                        finalValue = list.stream()
                            .filter(Objects::nonNull)
                            .map(Object::toString)
                            .collect(Collectors.joining(","));
                    }
                    else {
                        finalValue = String.valueOf(value);
                    }
                }
                else {
                    if (isDynamicTimeDefaultValue(defaultValue)) {
                        finalValue = null;
                        runtimeDefaultValue = null;
                    }
                    else {
                        finalValue = processDefaultValue(defaultValue);
                    }
                }
            }

            // 如果是必需字段但没有值，抛出异常
            if (template.isRequired() && StringUtils.isBlank(finalValue)) {
                throw new IllegalArgumentException("Required filter field missing: " + template.getRequestFieldName());
            }

            // 构建新的ESFilterItem实例
            return ESFilterItem.builder()
                .operationType(template.getOperationType())
                .operationValue(finalValue)
                .esFieldName(template.getEsFieldName())
                .requestFieldName(template.getRequestFieldName())
                .required(template.isRequired())
                .defaultValue(runtimeDefaultValue)
                .group(template.getGroup())
                .build();

        }
        catch (Exception e) {
            log.error("Error creating ESFilterItem from ProcessContext for field: {}, error: {}",
                    template.getRequestFieldName(), e.getMessage());
            return null;
        }
    }

    private static String processDefaultValue(String defaultValue) {
        if (StringUtils.isBlank(defaultValue)) {
            return defaultValue;
        }
        if (Objects.equals(TIMESTAMP_PREFIX, defaultValue)) {
            return System.currentTimeMillis() + "";
        }
        if (StringUtils.startsWith(defaultValue, TIMESTAMP_PREFIX + "-")) {
            String suffix = StringUtils.substringAfter(defaultValue, TIMESTAMP_PREFIX + "-");
            if (StringUtils.endsWithIgnoreCase(suffix, "d")) {
                String daysStr = StringUtils.removeEndIgnoreCase(suffix, "d");
                if (NumberUtils.isCreatable(daysStr)) {
                    long days = NumberUtils.toLong(daysStr);
                    return String.valueOf(System.currentTimeMillis() / 1000 - days * 24 * 60 * 60);
                }
            }
            throw new IllegalArgumentException("Invalid timestamp offset expression: " + defaultValue);
        }
        return defaultValue;
    }

    private static boolean isDynamicTimeDefaultValue(String defaultValue) {
        return StringUtils.equals(defaultValue, TIMESTAMP_PREFIX)
                || StringUtils.startsWith(defaultValue, TIMESTAMP_PREFIX + "-");
    }

    private static boolean shouldApplyDynamicTimeFilter(Object requestValue) {
        if (requestValue == null) {
            return false;
        }
        String value = String.valueOf(requestValue).trim();
        if (StringUtils.isBlank(value)) {
            return false;
        }
        return "1".equals(value);
    }

    /**
     * 批量从ProcessContext创建ESFilterItem列表
     * @param templates 模板ESFilterItem列表
     * @param processContext 处理上下文
     * @return 过滤后的有效ESFilterItem列表
     */
    public static List<ESFilterItem> fromProcessContext(List<ESFilterItem> templates, ProcessContext processContext) {
        if (templates == null || templates.isEmpty()) {
            return Collections.emptyList();
        }

        return templates.stream()
            .map(template -> fromProcessContext(template, processContext))
            .filter(Objects::nonNull)
            .filter(ESFilterItem::hasValidValue)
            .collect(Collectors.toList());
    }

}
