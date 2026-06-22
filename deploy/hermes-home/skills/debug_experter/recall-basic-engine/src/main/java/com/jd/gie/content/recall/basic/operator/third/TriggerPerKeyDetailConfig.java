package com.jd.gie.content.recall.basic.operator.third;

import lombok.Data;

import java.util.List;

/**
 * 每条 key 召回结果的细粒度控制：多段取数 + 排序/抽样 + 合并策略 + 最终截断。 仅当本配置非空且 segments 非空时生效，否则走原有
 * triggerCountPerKey 逻辑。
 * <p>
 * 配置示例（range 为 1-based 闭区间 [from, to]，仅支持数组）： <pre>
 * {
 *   "triggerCountPerKey": 20,
 *   "triggerPerKeyDetailConfig": {
 *     "mergeStrategy": "snake",
 *     "segments": [
 *       { "range": [1, 10], "num": 5, "sort": "rank" },
 *       { "range": [11, 20], "num": 5, "sort": "random" },
 *       { "range": [21, 30], "num": 5, "sort": "index" }
 *     ]
 *   }
 * }
 * </pre>
 */
@Data
public class TriggerPerKeyDetailConfig {

    /** 多段合并方式：snake=蛇形交错，空或其它=按段顺序拼接 */
    private String mergeStrategy;

    /** 各段配置列表 */
    private List<TriggerPerKeySegmentConfig> segments;

}
