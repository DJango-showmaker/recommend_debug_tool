package com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy;

import lombok.Getter;

/**
 * 策略类型枚举，定义处理顺序 执行顺序：去重 → 过滤 → 排序 → 配额
 *
 * @author recall-basic-engine
 */
@Getter
public enum StrategyType {

    /**
     * 去重策略 优先级最高，首先执行
     */
    DEDUPLICATION("deduplication", 1),

    /**
     * 过滤策略 在去重后执行
     */
    FILTER("filter", 2),

    /**
     * 排序策略 在过滤后执行
     */
    SORT("sort", 3),

    /**
     * 配额策略 最后执行
     */
    QUOTA("quota", 4);

    /**
     * 策略类型名称，用于配置中的key
     */
    private final String name;

    /**
     * 执行顺序，数字越小优先级越高
     */
    private final int order;

    StrategyType(String name, int order) {
        this.name = name;
        this.order = order;
    }

    /**
     * 根据名称获取策略类型
     * @param name 策略类型名称
     * @return 策略类型枚举，如果未找到返回null
     */
    public static StrategyType fromName(String name) {
        for (StrategyType type : values()) {
            if (type.name.equals(name)) {
                return type;
            }
        }
        return null;
    }

}
