package com.jd.gie.content.recall.basic.model;

import lombok.Data;

import java.util.Map;

@Data
public class TianjiRecallConfig extends EmbRecallConfig {

    private String assemblyQuery;

    private Map<String, String> kvPairs;

    private Integer sqlTimeout;

    private int embeddingDim;

    private int parallelism;

    private boolean needNormVec;

    /** 合并模式：global（全局去重排序）或 quota（分片公平配额） */
    private String mergeMode = MERGE_MODE_GLOBAL;

    /** 合并模式常量：全局去重 + 全局排序 + topN */
    public static final String MERGE_MODE_GLOBAL = "global";

    /** 合并模式常量：分片公平配额分配 */
    public static final String MERGE_MODE_QUOTA = "quota";

}
