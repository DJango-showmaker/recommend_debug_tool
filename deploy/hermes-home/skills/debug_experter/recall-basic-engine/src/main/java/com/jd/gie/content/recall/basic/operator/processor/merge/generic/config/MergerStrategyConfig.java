package com.jd.gie.content.recall.basic.operator.processor.merge.generic.config;

import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * 合并策略配置类
 *
 * 配置结构: { "strategyConfig": { "deduplication": [ { "strategyClass":
 * "com.jd.xxx.CommonDeduplicationStrategy", "params": { "dedupExpr":
 * "item.getFieldValue('skuId')" } } ], "filter": [...], "sort": [...], "quota": [...] } }
 *
 * @author recall-basic-engine
 */
@Data
public class MergerStrategyConfig {

    /**
     * 策略配置 Key: 策略类型名称 ("deduplication" | "filter" | "sort" | "quota") Value:
     * 该类型的策略实例配置列表（支持多个策略串联）
     *
     * 每个策略实例配置包含： - strategyClass: 策略实现类全限定名 - params: 策略参数 Map
     */
    private Map<String, List<Map<String, Object>>> strategyConfig;

}
