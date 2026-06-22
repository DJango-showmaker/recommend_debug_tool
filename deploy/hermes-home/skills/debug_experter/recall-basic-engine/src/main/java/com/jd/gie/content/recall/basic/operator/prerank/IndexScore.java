package com.jd.gie.content.recall.basic.operator.prerank;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.experimental.Accessors;

/**
 * @author hanxiaotao
 * @since 2025-03-10 星期一 14:22
 */

@AllArgsConstructor
@Data
@Accessors(chain = true)
public class IndexScore implements Comparable<IndexScore> {

    int index;

    double score;

    @Override
    public int compareTo(IndexScore o) {
        if (this.score > o.getScore()) {
            return -1;
        }
        else if (this.score < o.getScore()) {
            return 1;
        }
        return 0;
    }

}
