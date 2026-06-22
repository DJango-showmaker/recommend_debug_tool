package com.jd.gie.content.recall.basic.operator.utils.vearch;

import com.google.common.collect.Lists;
import com.jd.gie.content.recall.basic.operator.utils.AviatorEvaluatorUtil;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class VearchFilter {

    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    @Builder
    public static class FilterConfig {

        private String operate;

        private String rawFieldName;

        private String filedDataRule;

        private String vearchFieldName;

        private Object operateValue;

    }

    /**
     * conditions 具体过滤条件, 目前支持两类字段类型过滤, 数值类型和字符串类型(包括字符串数组类型) 数值类型操作符: >, >=, <, <= ;
     * 字符串操作符类型 IN, NOT IN。
     */
    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    @Builder
    public static class Condition {

        private String field;

        private String operator;

        private Object value;

    };

    private String operator = "AND";

    private List<Condition> conditions;

    public static VearchFilter getConditions(Map<String, Object> env, List<FilterConfig> filterConfigs) {
        if (Objects.isNull(filterConfigs) || filterConfigs.isEmpty()) {
            return null;
        }
        VearchFilter vearchFilter = VearchFilter.builder().operator("AND").conditions(Lists.newArrayList()).build();
        for (FilterConfig filterConfig : filterConfigs) {
            Object value = null;
            if ("IN".equals(filterConfig.getOperate()) || "NOT IN".equals(filterConfig.getOperate())) {
                Object rawValue;
                if (filterConfig.getFiledDataRule() != null && env != null) {
                    rawValue = AviatorEvaluatorUtil.execute(filterConfig.getFiledDataRule(), env);
                }
                else {
                    rawValue = filterConfig.getOperateValue();
                }

                if (rawValue instanceof String) {
                    value = Lists.newArrayList(rawValue);
                }
                else if (rawValue instanceof Collection) {
                    value = Lists.newArrayList((Collection) rawValue);
                }
            }
            vearchFilter.getConditions()
                .add(Condition.builder()
                    .field(filterConfig.getVearchFieldName())
                    .operator(filterConfig.getOperate())
                    .value(value)
                    .build());
        }
        return vearchFilter;
    }

}
