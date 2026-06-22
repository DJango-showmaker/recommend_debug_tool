package com.jd.gie.content.recall.basic.operator.third;

import com.jd.gie.content.recall.basic.operator.third.es.ESFilterItem;
import com.jd.gie.content.recall.basic.model.ESRecallConfig;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.elasticsearch.index.query.BoolQueryBuilder;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

@Builder
@Data
@AllArgsConstructor
public class ESInvokeParam {

    private ProcessContext processContext;

    private String searchQuery;

    private List<TriggerItem> triggerItems;

    private List<String> queryExpansions;

    private String indexName;

    private boolean needSource;

    private List<String> sourceIncludes;

    /**
     * 用于ES请求的可变字段列表，从不可变的sourceIncludes初始化 所有对sourceIncludes的修改操作都应该操作此字段
     */
    private List<String> requestSourceFields;

    private List<String> storedFields;

    private Map<String, String> fieldMapping;

    private List<String> multiValueFields;

    private int returnCount;

    private String pkField;

    private Map<String, Map<String, String>> fieldConfig;

    private List<String> searchFields;

    private FunctionScoreConfig functionScoreConfig;

    private Map<String, Object> searchRequestConfig;

    // summary fetch
    private List<String> pkItemList;

    private List<String> summaryFields;

    private ESRecallConfig recallConfig;

    private String invokeNodeId;

    // 去掉requestFilterMap，改为直接使用处理后的ESFilterItem列表
    private List<ESFilterItem> processedFilterItems;

    private BiConsumer<BoolQueryBuilder, ESInvokeParam> bizFilterFunc;

    private Object contextFilterData;

    private String esQueryScript;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FunctionScoreConfig {

        private List<FunctionScoreItem> funcScoreConfig;

        private String scoreMode;

        private String boostMode;

        private float boost;

    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FunctionScoreItem {

        private String field;

        private Map<String, String> config;

    }

}
