package com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy;

/**
 * 过滤操作符枚举
 *
 * 支持推荐召回服务常见的过滤需求
 */
public enum FilterOp {

    /** 等于 == */
    EQ("eq"),

    /** 不等于 != */
    NEQ("neq"),

    /** 大于 > */
    GT("gt"),

    /** 大于等于 >= */
    GTE("gte"),

    /** 小于 < */
    LT("lt"),

    /** 小于等于 <= */
    LTE("lte"),

    /** 在列表中 */
    IN("in"),

    /** 不在列表中 */
    NOT_IN("not_in"),

    /** 为空 */
    IS_NULL("is_null"),

    /** 非空 */
    NOT_NULL("not_null"),

    /** 区间 [min, max] */
    BETWEEN("between");

    private final String code;

    FilterOp(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    /**
     * 根据code获取枚举
     */
    public static FilterOp fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (FilterOp op : values()) {
            if (op.code.equalsIgnoreCase(code)) {
                return op;
            }
        }
        return null;
    }

}
