package com.jd.gie.content.recall.basic.operator.utils.vearch;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class SearchEmbeddingConfig {

    private String version;

    private String dbName;

    private String spaceName;

    private List<String> allFields;

    private SearchReq.VecIndexType vecIndexType;

    private String searchVecField;

    // 实体字段
    private String entityField;

    private List<VearchFilter.FilterConfig> filterConfigs;

    private SearchReq.HnswParam hnswParam;

    // 最小的相似度
    private float v_minScore = 0.5f;

    // 搜索时返回的向量个数
    private int topK = 5;

}
