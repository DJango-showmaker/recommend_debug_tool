package com.jd.gie.content.recall.basic.model;

import com.jd.gie.content.recall.basic.model.data.CommonESCacheConfig;
import com.jd.gie.content.recall.basic.model.data.ESSortParam;
import com.jd.gie.content.recall.basic.operator.third.ESInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.es.ESFilterItem;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class ESRecallConfig extends CommonRecallConfig {

    private String indexName;

    private List<String> sourceIncludes;

    private List<String> storedFields;

    private Map<String, String> fieldMapping;

    private List<String> multiValues;

    private String pkField;

    private Map<String, Map<String, String>> fieldConfig;

    private List<String> searchFields;

    private String searchQueryParam;

    private Map<String, Object> defaultFilterConfig;

    private Map<String, String> requestFilterConfig;

    private List<ESFilterItem> requestFilterItems;

    private List<String> notEmptyFilters;

    private List<ESSortParam> sortConfig;

    private ESInvokeParam.FunctionScoreConfig functionScoreConfig;

    private Map<String, Object> rangeFilterConfig;

    private Map<String, Object> nestedRangeFilterConfig;

    private String distinctKey;

    private String triggerParam;

    private String triggerParamName;

    private CommonESCacheConfig commonCacheConfig;

    private String activityType;

    private String subSkuSortStrategy;

    private String esQueryScript;

    private Boolean isTriggerRequired;

    private String skuFieldName;

    /**
     * 数据源映射，key为index_name，value为实际使用的indexName
     */
    private Map<String, String> dataSourceMapping;

    private List<String> matchNameFields;

}
