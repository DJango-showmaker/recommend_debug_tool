package com.jd.gie.content.recall.basic.operator.third;

import lombok.Data;

import java.util.List;

/**
 * 单段配置：从 list 的指定 1-based 区间内取元素，按 sort 策略排序/抽样后保留 num 个。 range 仅支持两元素数组 [from, to]，如 [1,
 * 10] 表示第 1 到第 10 个元素。
 */
@Data
public class TriggerPerKeySegmentConfig {

    /** 1-based 闭区间 [from, to]，如 [1, 10] 表示取第 1～10 个元素 */
    private List<Integer> range;

    /** 该段最终保留个数（截断） */
    private Integer num;

    /** 排序策略：random=随机取，rank=按 compareTo 排序取前 N，index=保持原序取前 N */
    private String sort;

}
