package com.jd.gie.content.recall.basic.operator.utils;

import cn.hutool.core.util.StrUtil;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.index.query.RangeQueryBuilder;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public enum ESFilterOperator {

    TERM("term") {
        @Override
        public Object validateAndConvert(String value) {
            if (StringUtils.isBlank(value)) {
                return null;
            }
            return value.trim();
        }

        @Override
        public void buildQuery(BoolQueryBuilder topQuery, String fieldName, Object value) {
            if (value != null) {
                topQuery.filter(QueryBuilders.termQuery(fieldName, value));
            }
        }
    },

    TERMS("terms") {
        @Override
        public Object validateAndConvert(String value) {
            if (StringUtils.isBlank(value)) {
                return Collections.emptyList();
            }
            return StrUtil.split(value, ",", true, true);
        }

        @Override
        public void buildQuery(BoolQueryBuilder topQuery, String fieldName, Object value) {
            if (value instanceof List && !((List<?>) value).isEmpty()) {
                topQuery.filter(QueryBuilders.termsQuery(fieldName, (List<?>) value));
            }
        }
    },

    LTE("lte") {
        @Override
        public Object validateAndConvert(String value) {
            if (StringUtils.isBlank(value)) {
                return null;
            }
            if (!NumberUtils.isCreatable(value)) {
                throw new IllegalArgumentException("LTE operator requires numeric value, got: " + value);
            }
            return NumberUtils.createNumber(value);
        }

        @Override
        public void buildQuery(BoolQueryBuilder topQuery, String fieldName, Object value) {
            if (value != null) {
                topQuery.filter(QueryBuilders.rangeQuery(fieldName).lte(value));
            }
        }
    },

    GTE("gte") {
        @Override
        public Object validateAndConvert(String value) {
            if (StringUtils.isBlank(value)) {
                return null;
            }
            if (!NumberUtils.isCreatable(value)) {
                throw new IllegalArgumentException("GTE operator requires numeric value, got: " + value);
            }
            return NumberUtils.createNumber(value);
        }

        @Override
        public void buildQuery(BoolQueryBuilder topQuery, String fieldName, Object value) {
            if (value != null) {
                topQuery.filter(QueryBuilders.rangeQuery(fieldName).gte(value));
            }
        }
    },

    LT("lt") {
        @Override
        public Object validateAndConvert(String value) {
            if (StringUtils.isBlank(value)) {
                return null;
            }
            if (!NumberUtils.isCreatable(value)) {
                throw new IllegalArgumentException("LT operator requires numeric value, got: " + value);
            }
            return NumberUtils.createNumber(value);
        }

        @Override
        public void buildQuery(BoolQueryBuilder topQuery, String fieldName, Object value) {
            if (value != null) {
                topQuery.filter(QueryBuilders.rangeQuery(fieldName).lt(value));
            }
        }
    },

    GT("gt") {
        @Override
        public Object validateAndConvert(String value) {
            if (StringUtils.isBlank(value)) {
                return null;
            }
            if (!NumberUtils.isCreatable(value)) {
                throw new IllegalArgumentException("GT operator requires numeric value, got: " + value);
            }
            return NumberUtils.createNumber(value);
        }

        @Override
        public void buildQuery(BoolQueryBuilder topQuery, String fieldName, Object value) {
            if (value != null) {
                topQuery.filter(QueryBuilders.rangeQuery(fieldName).gt(value));
            }
        }
    },

    EXISTS("exists") {
        @Override
        public Object validateAndConvert(String value) {
            // exists查询不需要值，返回true表示需要存在性检查
            return true;
        }

        @Override
        public void buildQuery(BoolQueryBuilder topQuery, String fieldName, Object value) {
            topQuery.filter(QueryBuilders.existsQuery(fieldName));
        }
    },

    RANGE("range") {
        @Override
        public Object validateAndConvert(String value) {
            if (StringUtils.isBlank(value)) {
                return null;
            }
            // 支持格式: "min,max" 或 "min," 或 ",max"
            String[] parts = value.split(",", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("RANGE operator requires format 'min,max', got: " + value);
            }

            Number min = StringUtils.isNotBlank(parts[0]) ? NumberUtils.createNumber(parts[0]) : null;
            Number max = StringUtils.isNotBlank(parts[1]) ? NumberUtils.createNumber(parts[1]) : null;

            return new RangeValue(min, max);
        }

        @Override
        public void buildQuery(BoolQueryBuilder topQuery, String fieldName, Object value) {
            if (value instanceof RangeValue) {
                RangeValue rangeValue = (RangeValue) value;
                RangeQueryBuilder rangeQuery = QueryBuilders.rangeQuery(fieldName);
                if (rangeValue.getMin() != null) {
                    rangeQuery.gte(rangeValue.getMin());
                }
                if (rangeValue.getMax() != null) {
                    rangeQuery.lte(rangeValue.getMax());
                }
                topQuery.filter(rangeQuery);
            }
        }
    };

    private final String operatorName;

    ESFilterOperator(String operatorName) {
        this.operatorName = operatorName;
    }

    public String getOperatorName() {
        return operatorName;
    }

    /**
     * 校验并转换操作值
     * @param value 原始字符串值
     * @return 转换后的值，用于ES查询
     */
    public abstract Object validateAndConvert(String value);

    /**
     * 构建ES查询条件
     * @param topQuery 顶层布尔查询构建器
     * @param fieldName ES字段名
     * @param value 转换后的值
     */
    public abstract void buildQuery(BoolQueryBuilder topQuery, String fieldName, Object value);

    public static ESFilterOperator fromString(String operatorName) {
        return Arrays.stream(values())
            .filter(op -> op.getOperatorName().equals(operatorName))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Unknown operator: " + operatorName));
    }

    /**
     * 范围查询值对象
     */
    public static class RangeValue {

        private final Number min;

        private final Number max;

        public RangeValue(Number min, Number max) {
            this.min = min;
            this.max = max;
        }

        public Number getMin() {
            return min;
        }

        public Number getMax() {
            return max;
        }

    }

}