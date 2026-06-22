package com.jd.gie.content.recall.basic.operator.utils;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

@Data
public class NegativeFeedbackConfig extends CommonRecallConfig {

    private String datasourceId;

    private String itemDataSource;

    private Map<Integer, String> negativeFeedbackType;

    private long withinMinute;

    /**
     * key : type(String) -> position type(Json)->JsonKey
     */
    private LinkedHashMap<String, String> extField;

    // key:column value:dimension
    Map<String, String> columnDimension;

    // key:reason value:dimension
    Map<String, String> reasonDimension;

    // key:reason value:columnn
    Map<String, String> reasonColumn;

}
