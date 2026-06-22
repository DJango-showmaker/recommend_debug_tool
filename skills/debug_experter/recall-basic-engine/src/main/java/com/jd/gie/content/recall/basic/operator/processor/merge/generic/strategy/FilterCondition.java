package com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy;

import lombok.Data;

/**
 * 过滤条件类
 *
 * 表示单个过滤条件：field op value
 */
@Data
public class FilterCondition {

    /** 字段名 */
    private String field;

    /** 操作符 */
    private FilterOp op;

    /** 比较值（可以是单值、列表或区间） */
    private Object value;

    public FilterCondition() {
    }

    public FilterCondition(String field, FilterOp op, Object value) {
        this.field = field;
        this.op = op;
        this.value = value;
    }

}
