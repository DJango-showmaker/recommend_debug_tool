package com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy;

import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.framework.common.config.context.ProcessContext;

import java.util.List;

/**
 * 统一的合并策略接口 所有策略（去重、过滤、排序、配额）都实现此接口
 *
 * @author recall-basic-engine
 */
public interface MergerStrategy {

    /**
     * 执行策略处理
     * @param items 输入的召回项列表
     * @param context 处理上下文，包含配置参数等信息
     * @return 处理后的召回项列表
     */
    List<BasicRecallItem> execute(List<BasicRecallItem> items, ProcessContext context);

    /**
     * 获取策略类型
     * @return 策略类型枚举
     */
    StrategyType getType();

}
