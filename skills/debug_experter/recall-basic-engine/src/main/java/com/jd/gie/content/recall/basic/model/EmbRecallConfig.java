package com.jd.gie.content.recall.basic.model;

import com.jd.gie.content.recall.basic.model.data.FilterOperationConfig;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class EmbRecallConfig extends CommonRecallConfig {

    private int topN;

    private String embIndexName;

    private String topNParamName;

    private String queryVecParamName;

    private List<FilterOperationConfig> reqFilters;

    private List<FilterOperationConfig> defaultFilters;

    private Map<String, Object> requestParams;

    private List<String> sourceFields;

    private double minScore;

    private String pkField;

    private int efSearch;

    private String metricType;

}
