package com.jd.gie.content.recall.basic.operator.utils.vearch;

import lombok.*;

import java.util.List;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class SearchReq {

    @AllArgsConstructor
    @Getter
    public enum VecIndexType {

        IVFPQ("IVFPQ"), HNSW("HNSW"),

        ;

        private final String name;

    };

    @NoArgsConstructor
    @AllArgsConstructor
    @Data
    @Builder
    public static class HnswParam {

        // 度量单位(距离)
        private String metricType;

        private int efSearch;

    }

    private String dbName;

    private String spaceName;

    private String searchField;

    private double[] searchVec;

    private List<String> fields;

    private VearchFilter filters;

    private int topk;

    private float minScore;

    private VecIndexType vecIndexType;

    private HnswParam hnswParam;

}
