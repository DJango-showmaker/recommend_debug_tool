package com.jd.gie.content.recall.basic.operator.third;

import cn.hutool.core.util.StrUtil;
import com.google.common.base.Joiner;
import com.google.common.collect.Lists;
import com.jd.framework.thread.core.spring.DongThreadPoolTaskExecutorBean;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.model.ESDataSourceConfig;
import com.jd.gie.content.recall.basic.model.ESRecallConfig;
import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.gie.content.recall.basic.model.data.ESSortParam;
import com.jd.gie.content.recall.basic.operator.third.es.*;
import com.jd.gie.content.recall.basic.operator.third.es.queryutils.EsCriteria;
import com.jd.gie.content.recall.basic.operator.third.es.queryutils.EsQuery;
import com.jd.gie.content.recall.basic.operator.third.es.queryutils.EsQueryBuilder;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.enums.Type;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.gie.framework.common.util.ThreadUtils;
import com.jd.gie.framework.common.util.spring.SpringUtils;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.graphengine.core.utils.StringUtils;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.apache.lucene.search.join.ScoreMode;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.common.document.DocumentField;
import org.elasticsearch.common.lucene.search.function.CombineFunction;
import org.elasticsearch.common.lucene.search.function.FieldValueFactorFunction;
import org.elasticsearch.common.lucene.search.function.FunctionScoreQuery;
import org.elasticsearch.core.TimeValue;
import org.elasticsearch.index.query.*;
import org.elasticsearch.index.query.functionscore.FieldValueFactorFunctionBuilder;
import org.elasticsearch.index.query.functionscore.FunctionScoreQueryBuilder;
import org.elasticsearch.index.query.functionscore.ScoreFunctionBuilders;
import org.elasticsearch.rest.RestStatus;
import org.elasticsearch.script.Script;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.search.collapse.CollapseBuilder;
import org.elasticsearch.search.sort.SortOrder;

import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.stream.Collectors;

@Data
@Slf4j
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
public abstract class AbstractESInvoker extends AbstractInvoker<SearchRequest, Object, List<ESRecallItem>> {

    private static final Random random = new Random(System.currentTimeMillis());

    private static final Joiner LIST_JOINER = Joiner.on(",");

    private static final String LAST_7_DAY = "last7d";

    private static final String LAST_30_DAY = "last30d";

    private static final String NOW = "now";

    private static final String FILTER_TYPE_RANGE = "range";

    private static final String FILTER_TYPE_COMMON = "common";

    private static final String FILTER_VALUE_CONFIG = "config";

    private static final String FILTER_VALUE_CONTEXT = "context";

    protected ESInvokeParam invokeParam;

    private ESDataSourceConfig esConfig;

    private String esSource;

    private Object service;

    private Type type;

    protected static final ExecutorService EXECUTOR_SERVICE = ThreadUtils.ioExecutorService();

    protected ExecutorService esExecutor;

    public AbstractESInvoker() {
        buildSearchThreadPool();
    }

    public AbstractESInvoker(String esSource) {
        this.esSource = esSource;
        buildSearchThreadPool();
    }

    public AbstractESInvoker(ESDataSourceConfig esConfig) {
        this.esConfig = esConfig;
        buildSearchThreadPool();
    }

    private void buildSearchThreadPool() {
        try {
            DongThreadPoolTaskExecutorBean executorService = SpringUtils.getBean("bizESSearchExecutor");
            if (executorService != null) {
                esExecutor = executorService.getThreadPoolExecutor();
            }
            else {
                esExecutor = EXECUTOR_SERVICE;
            }
        }
        catch (Exception e) {
            LogUtil.warn("build search thread pool failed use default", e);
            esExecutor = EXECUTOR_SERVICE;
        }
    }

    /**
     * 获取用于ES请求的字段列表，优先使用requestSourceFields，如果为空则回退到sourceIncludes
     * @return 字段列表
     */
    protected List<String> getRequestSourceFields() {
        if (invokeParam.getRequestSourceFields() != null) {
            return invokeParam.getRequestSourceFields();
        }
        return invokeParam.getSourceIncludes();
    }

    protected SearchRequest createSearchRequest() {
        SearchSourceBuilder sourceBuilder = new SearchSourceBuilder();
        BoolQueryBuilder boolQuery = buildQuery(invokeParam);
        if (invokeParam.isNeedSource()) {
            List<String> sourceFields = getRequestSourceFields();
            if (sourceFields != null && !sourceFields.isEmpty()) {
                sourceBuilder.fetchSource(sourceFields.toArray(new String[0]), new String[] {});
            }
        }
        if (CollectionUtils.isNotEmpty(invokeParam.getStoredFields())) {
            sourceBuilder.storedFields(invokeParam.getStoredFields());
        }

        BoolQueryBuilder topBoolQuery = QueryBuilders.boolQuery();
        buildFunctionScoreQuery(topBoolQuery, boolQuery, invokeParam);

        if (invokeParam.getRecallConfig().getDefaultFilterConfig() != null
                && !invokeParam.getRecallConfig().getDefaultFilterConfig().isEmpty()) {
            invokeParam.getRecallConfig().getDefaultFilterConfig().forEach((field, filterValues) -> {
                buildDefaultFilters(topBoolQuery, field, filterValues);
            });
        }
        sourceBuilder.query(topBoolQuery);

        sourceBuilder.sort("_score", SortOrder.DESC);
        int returnCount = invokeParam.getReturnCount();
        returnCount = returnCount <= 0 ? 10 : returnCount;
        sourceBuilder.size(returnCount);
        LogUtil.debug("search request={}", sourceBuilder);
        return new SearchRequest(invokeParam.getIndexName()).source(sourceBuilder);
    }

    protected BoolQueryBuilder buildQuery(ESInvokeParam invokeParam) {
        BoolQueryBuilder boolQuery = QueryBuilders.boolQuery();
        if (CollectionUtils.isEmpty(invokeParam.getSearchFields())) {
            return boolQuery;
        }
        for (String field : invokeParam.getSearchFields()) {
            Map<String, String> config = invokeParam.getFieldConfig().getOrDefault(field, null);
            if (config == null) {
                continue;
            }
            if ("text".equals(config.get("type"))) {
                List<String> allQueries = new ArrayList<>();
                List<String> searchQuery = getSearchQuery(invokeParam);
                if (searchQuery != null) {
                    allQueries.addAll(searchQuery);
                }
                if (CollectionUtils.isNotEmpty(invokeParam.getQueryExpansions())) {
                    allQueries.addAll(invokeParam.getQueryExpansions());
                }
                if ("true".equals(config.get("phraseSearch"))) {
                    for (String query : allQueries) {
                        MatchPhraseQueryBuilder matchQuery = QueryBuilders.matchPhraseQuery(field, query);
                        float boost = NumberUtils.parseNumber(config.getOrDefault("boost", "1.0"), Float.class);
                        matchQuery.boost(boost);
                        boolQuery.should(matchQuery);
                    }
                }
                else {
                    MatchQueryBuilder matchQuery = QueryBuilders.matchQuery(field, String.join(" ", allQueries))
                        .operator(Operator.OR);
                    float boost = NumberUtils.parseNumber(config.getOrDefault("boost", "1.0"), Float.class);
                    matchQuery.boost(boost);
                    boolQuery.should(matchQuery);
                }
            }
            else if ("keyword".equals(config.get("type"))) {
                List<String> allTerms = new ArrayList<>();
                List<String> searchQuery = getSearchQuery(invokeParam);
                if (searchQuery != null) {
                    allTerms.addAll(searchQuery);
                }
                if (CollectionUtils.isNotEmpty(invokeParam.getQueryExpansions())) {
                    allTerms.addAll(invokeParam.getQueryExpansions());
                }
                if (CollectionUtils.isNotEmpty(allTerms)) {
                    TermsQueryBuilder termsQuery = QueryBuilders.termsQuery(field, allTerms);
                    float boost = NumberUtils.parseNumber(config.getOrDefault("boost", "1.0"), Float.class);
                    termsQuery.boost(boost);
                    boolQuery.should(termsQuery);
                }
            }
        }
        if (CollectionUtils.isNotEmpty(invokeParam.getSearchFields()) && !boolQuery.hasClauses()) {
            throw new RuntimeException(LIST_JOINER.join(invokeParam.getSearchFields()) + " lack query, abort");
        }
        return boolQuery;
    }

    private List<String> getSearchQuery(ESInvokeParam invokeParam) {
        if (invokeParam.getSearchQuery() != null) {
            return List.of(invokeParam.getSearchQuery());
        }

        if (invokeParam.getRecallConfig().getSearchQueryParam() != null) {
            ProcessContext processContext = invokeParam.getProcessContext();
            Opt16<Object> value = RequestUtils.getProcessContextValue(processContext,
                    invokeParam.getRecallConfig().getSearchQueryParam());
            if (value.isPresent()) {
                if (value instanceof List) {
                    return (List<String>) value.get();
                }
                else {
                    return List.of(value.get().toString());
                }
            }
        }
        return null;
    }

    protected void buildFunctionScoreQuery(BoolQueryBuilder topBoolQuery, BoolQueryBuilder boolQuery,
            ESInvokeParam invokeParam) {
        ESInvokeParam.FunctionScoreConfig functionScoreConfig = invokeParam.getFunctionScoreConfig();
        if (functionScoreConfig != null && functionScoreConfig.getFuncScoreConfig() != null) {
            FunctionScoreQueryBuilder functionScoreQueryBuilder = QueryBuilders.functionScoreQuery(boolQuery,
                    functionScoreConfig.getFuncScoreConfig().stream().map(item -> {
                        String field = item.getField();
                        Map<String, String> config = item.getConfig();
                        String valueType = config.get("value_type");
                        if ("value".equals(valueType)) {
                            FieldValueFactorFunctionBuilder builder = ScoreFunctionBuilders
                                .fieldValueFactorFunction(field)
                                .factor(NumberUtils.parseNumber(config.getOrDefault("factor", "1.0"), Float.class))
                                .missing(NumberUtils.parseDouble(config.getOrDefault("missing", "0")))
                                .setWeight(NumberUtils.parseNumber(config.getOrDefault("weight", "1.0"), Float.class));
                            String modifier = config.get("modifier");
                            if ("log2p".equals(modifier)) {
                                builder.modifier(FieldValueFactorFunction.Modifier.LOG2P);
                            }
                            else if ("none".equals(modifier)) {
                                builder.modifier(FieldValueFactorFunction.Modifier.NONE);
                            }
                            else if ("square".equals(modifier)) {
                                builder.modifier(FieldValueFactorFunction.Modifier.SQUARE);
                            }
                            else if ("sqrt".equals(modifier)) {
                                builder.modifier(FieldValueFactorFunction.Modifier.SQRT);
                            }
                            else {
                                builder.modifier(FieldValueFactorFunction.Modifier.NONE);
                            }
                            return new FunctionScoreQueryBuilder.FilterFunctionBuilder(builder);
                        }
                        else if ("term".equals(valueType)) {
                            String termValue = config.get("termValue");
                            float factor = NumberUtils.parseNumber(config.get("factor"), Float.class);
                            return new FunctionScoreQueryBuilder.FilterFunctionBuilder(
                                    QueryBuilders.termQuery(field, termValue),
                                    ScoreFunctionBuilders.weightFactorFunction(factor));
                        }
                        else if ("random".equals(valueType)) {
                            String seed = config.get("seed");
                            float weight = NumberUtils.parseNumber(config.getOrDefault("weight", "1.0"), Float.class);
                            if (seed != null && !seed.isEmpty()) {
                                return new FunctionScoreQueryBuilder.FilterFunctionBuilder(
                                        ScoreFunctionBuilders.randomFunction()
                                            .seed(Integer.parseInt(seed))
                                            .setWeight(weight));
                            }
                            else {
                                return new FunctionScoreQueryBuilder.FilterFunctionBuilder(
                                        ScoreFunctionBuilders.randomFunction().setWeight(weight));
                            }
                        }
                        return null;
                    }).filter(Objects::nonNull).toArray(FunctionScoreQueryBuilder.FilterFunctionBuilder[]::new));
            String scoreMode = functionScoreConfig.getScoreMode();
            if ("sum".equals(scoreMode)) {
                functionScoreQueryBuilder.scoreMode(FunctionScoreQuery.ScoreMode.SUM);
            }
            else if ("multiply".equals(scoreMode)) {
                functionScoreQueryBuilder.scoreMode(FunctionScoreQuery.ScoreMode.MULTIPLY);
            }
            else if ("max".equals(scoreMode)) {
                functionScoreQueryBuilder.scoreMode(FunctionScoreQuery.ScoreMode.MAX);
            }
            else {
                functionScoreQueryBuilder.scoreMode(FunctionScoreQuery.ScoreMode.SUM);
            }

            String boostMode = functionScoreConfig.getBoostMode();
            if ("sum".equals(boostMode)) {
                functionScoreQueryBuilder.boostMode(CombineFunction.SUM);
            }
            else if ("multiply".equals(boostMode)) {
                functionScoreQueryBuilder.boostMode(CombineFunction.MULTIPLY);
            }
            else if ("max".equals(boostMode)) {
                functionScoreQueryBuilder.boostMode(CombineFunction.MAX);
            }
            else if ("replace".equals(boostMode)) {
                functionScoreQueryBuilder.boostMode(CombineFunction.REPLACE);
            }
            else {
                functionScoreQueryBuilder.boostMode(CombineFunction.REPLACE);
            }
            if (functionScoreConfig.getBoost() > 0) {
                functionScoreQueryBuilder.boost(functionScoreConfig.getBoost());
            }
            topBoolQuery.must(functionScoreQueryBuilder);
        }
        else {
            if (boolQuery.hasClauses()) {
                topBoolQuery.must(boolQuery);
            }
        }
    }

    @Override
    public SearchRequest requestParse() {
        return createSearchRequest();
    }

    @Override
    public Opt16<List<ESRecallItem>> doInvoke() {
        if (esConfig != null) {
            service = BasicRecallDataSourceFactory.getDataSourceClient(BasicRecallDataSourceType.ES, esConfig);
            return super.doInvoke();
        }
        else {
            Opt16<ESDataSourceConfig> esConfigOpt = JsonUtils.getObjectFromGlobal(
                    RecConfigManager.getInstance().getGlobalConfig(), esSource, ESDataSourceConfig.class);
            if (esConfigOpt.isPresent()) {
                service = esConfigOpt
                    .map(config -> BasicRecallDataSourceFactory.getDataSourceClient(BasicRecallDataSourceType.ES,
                            config))
                    .orElseThrow(RuntimeException::new, "构建es client失败,esSource:" + esSource);
                return super.doInvoke();
            }
            else {
                LogUtil.error("Failed to get es config, {} dataSource:{}", ContextUtils.getNodeId(), esSource);
                return Opt16.empty();
            }
        }
    }

    @Override
    public Opt16<Object> invoke(SearchRequest request) {
        return Opt16.ofTry(() -> (Object) ((RestHighLevelClient) getService()).search(request, RequestOptions.DEFAULT))
            .ifFail(e -> {
                String errorMsg = String.format("调用失败 {}, es query:%s %s", ContextUtils.getNodeId(), request.toString(),
                        e.getMessage());
                LogUtil.error(errorMsg, e);
                throw new RuntimeException(errorMsg);
            });
    }

    @Override
    public Opt16<List<ESRecallItem>> responseParse(Opt16<Object> responseOpt) {
        if (!responseOpt.isPresent()) {
            LogUtil.warn("{} response is empty!", ContextUtils.getNodeId());
            if (TraceUtils.isTraceDebug()) {
                TraceUtils.addTraceLog("response is empty");
            }
            return Opt16.ofNullable(Collections.emptyList());
        }
        SearchResponse response = (SearchResponse) responseOpt.get();
        try {
            if (response.status() == RestStatus.OK && response.getHits().getHits() != null) {
                List<ESRecallItem> items = Lists.newArrayList();
                for (SearchHit hit : response.getHits().getHits()) {
                    if (TraceUtils.isTraceDebug()) {
                        TraceUtils.addTraceLog("search result hit:", hit);
                    }
                    ESRecallItem item = parseSearchDocument(hit);
                    if (!item.extData().containsKey(invokeParam.getPkField())) {
                        LogUtil.error("{} hit:{}", ContextUtils.getNodeId(), hit);
                        throw new RuntimeException("lack pkField:" + invokeParam.getPkField());
                    }
                    else {
                        item.itemKey(item.extData().get(invokeParam.getPkField()).toString());
                    }
                    items.add(item);
                }
                return Opt16.ofNullable(items);
            }
            else {
                String errorMsg = "ES search failed: " + response.status().toString();
                LogUtil.error(errorMsg);
                if (TraceUtils.isTraceDebug()) {
                    TraceUtils.addTraceLog(errorMsg);
                }
                throw new RuntimeException(errorMsg);
            }
        }
        catch (Exception e) {
            String errorMsg = "ES search 业务错误: " + e.getMessage();
            if (TraceUtils.isTraceDebug()) {
                TraceUtils.addTraceLog(errorMsg);
            }
            LogUtil.error(errorMsg, e);
            throw new RuntimeException(errorMsg);
        }
    }

    protected ESRecallItem parseSearchDocument(SearchHit hit) {
        ESRecallItem recallItem = new ESRecallItem();
        List<String> sourceFields = getRequestSourceFields();
        if (CollectionUtils.isNotEmpty(sourceFields)) {
            Map<String, Object> objectMap = hit.getSourceAsMap();
            if (objectMap == null) {
                LogUtil.warn("{} return source map is null, hit:{}", ContextUtils.getNodeId(), hit);
                if (TraceUtils.isTraceDebug()) {
                    TraceUtils.addTraceLog("%s return source map is null, hit:%s", ContextUtils.getNodeId(), hit);
                }
            }
            else {
                sourceFields.forEach(key -> {
                    String fieldName = invokeParam.getFieldMapping() != null
                            && invokeParam.getFieldMapping().containsKey(key) ? invokeParam.getFieldMapping().get(key)
                                    : key;
                    if (objectMap.containsKey(key)) {
                        recallItem.extData().put(fieldName, doParseSourceField(key, objectMap.get(key)));
                    }
                });
            }
        }

        if (CollectionUtils.isNotEmpty(invokeParam.getStoredFields())) {
            List<String> storedFields = invokeParam.getStoredFields();
            if (CollectionUtils.isNotEmpty(storedFields)) {
                Map<String, DocumentField> objectMap = hit.getDocumentFields();
                storedFields.forEach(key -> {
                    String fieldName = invokeParam.getFieldMapping() != null
                            && invokeParam.getFieldMapping().containsKey(key) ? invokeParam.getFieldMapping().get(key)
                                    : key;
                    if (objectMap.containsKey(key)) {
                        recallItem.extData().put(fieldName, doParseSourceField(key, objectMap.get(key)));
                    }
                });
            }
        }
        recallItem.matchScore(hit.getScore() * 1.0);
        return recallItem;
    }

    protected Object doParseSourceField(String key, Object value) {
        boolean isMulti = invokeParam.getMultiValueFields() != null && invokeParam.getMultiValueFields().contains(key);
        if (value instanceof Collection) {
            if (value instanceof List) {
                if (!isMulti) {
                    return LIST_JOINER
                        .join(((List<?>) value).stream().map(String::valueOf).collect(Collectors.toList()));
                }
                else {
                    return value;
                }
            }
            else {
                LogUtil.warn("not support field type! {}, isMulti:{}", value.getClass().getSimpleName(), isMulti);
                if (TraceUtils.isTraceDebug()) {
                    TraceUtils.addTraceLog("not support field type! %s, isMulti:%s", value.getClass().getSimpleName(),
                            isMulti);
                }
            }
        }
        else {
            if (!isMulti) {
                return value;
            }
            else {
                return Collections.singletonList(value);
            }
        }
        return null;
    }

    protected Object doParseDocumentField(String key, DocumentField field) {
        if (field == null) {
            LogUtil.info("document field is null");
            return null;
        }
        boolean isMulti = invokeParam.getMultiValueFields() != null && invokeParam.getMultiValueFields().contains(key);
        List<Object> value = field.getValues();
        if (!isMulti) {
            if (CollectionUtils.isNotEmpty(value)) {
                return value.get(0);
            }
            else {
                return null;
            }
        }
        else {
            return value;
        }
    }

    protected void fillItemExtData(Map<String, Object> objectMap, ESRecallItem item, List<String> skuList) {
        Map<String, String> fieldMapping = invokeParam.getRecallConfig().getFieldMapping();
        if (fieldMapping != null && !fieldMapping.isEmpty()) {
            for (Map.Entry<String, String> entry : fieldMapping.entrySet()) {
                String key = entry.getKey();
                if (!objectMap.containsKey(key)) {
                    continue;
                }
                String fieldName = entry.getValue();
                Object val = objectMap.get(key);
                if (val instanceof List) {
                    item.extMultiValueData().put(fieldName, (List<?>) val);
                }
                else {
                    item.extData().put(fieldName, val);
                }
            }
        }
        else {
            objectMap.forEach((key, value) -> {
                if (value instanceof List) {
                    item.extMultiValueData().put(key, (List<?>) value);
                }
                else {
                    item.extData().put(key, value);
                }
            });
        }
        if (CollectionUtils.isNotEmpty(skuList)) {
            item.extData().put("skuType", "0");
            String mappingKey = "sku";
            if (fieldMapping != null && fieldMapping.containsKey("sku")) {
                mappingKey = fieldMapping.get("sku");
            }
            if ("random".equals(invokeParam.getRecallConfig().getSubSkuSortStrategy())) {
                int index = random.nextInt(skuList.size());
                item.extData().put(mappingKey, skuList.get(index));
            }
            else if ("all".equals(invokeParam.getRecallConfig().getSubSkuSortStrategy())) {
                item.extData().put(mappingKey, skuList);
            }
            else {
                item.extData().put(mappingKey, skuList.get(0));
            }
        }
    }

    @Override
    public String getDataSource() {
        return esSource;
    }

    protected void buildFilters(BoolQueryBuilder topQuery, ESInvokeParam invokeParam) {
        if (invokeParam.getRecallConfig().getDefaultFilterConfig() != null
                && !invokeParam.getRecallConfig().getDefaultFilterConfig().isEmpty()) {
            invokeParam.getRecallConfig().getDefaultFilterConfig().forEach((field, filterValue) -> {
                buildDefaultFilters(topQuery, field, filterValue);
            });
        }

        Map<String, String> reqFilterConfig = invokeParam.getRecallConfig().getRequestFilterConfig();
        if (reqFilterConfig != null) {
            reqFilterConfig.forEach((key, value) -> {
                String reqValue = (String) ProcessContextUtil
                    .getValueFromProcessContext(invokeParam.getProcessContext(), value)
                    .orElse(null);
                if (reqValue != null) {
                    List<String> vals = StrUtil.split(reqValue, ",", true, true);
                    topQuery.filter(QueryBuilders.termsQuery(key, vals));
                }
            });
        }

        List<String> notEmptyKeys = invokeParam.getRecallConfig().getNotEmptyFilters();
        Opt16.ofNullable(notEmptyKeys).ifPresent(x -> x.forEach(o -> {
            ExistsQueryBuilder existsQueryBuilder = new ExistsQueryBuilder(o);
            topQuery.filter(existsQueryBuilder);
        }));

        List<ESFilterItem> processedFilterItems = invokeParam.getProcessedFilterItems();
        if (CollectionUtils.isNotEmpty(processedFilterItems)) {
            EsQuery esQuery = EsQuery.create();

            for (ESFilterItem filterItem : processedFilterItems) {
                try {
                    EsCriteria criteria = filterItem.buildCriteria();
                    if (criteria != null) {
                        String group = filterItem.getGroup();
                        if (StringUtils.isNotBlank(group)) {
                            // 有group的条件，使用should方法实现组内AND，组间OR
                            esQuery.should(group, criteria);
                        }
                        else {
                            // 没有group的条件，使用must方法（保持原有AND逻辑）
                            esQuery.must(criteria);
                        }
                    }
                }
                catch (Exception e) {
                    LogUtil.error("Error building filter query for item: {}, error: {}", filterItem, e.getMessage());
                }
            }
            BoolQueryBuilder filterQuery = QueryBuilders.boolQuery();
            EsQueryBuilder.buildQueryConditions(esQuery, filterQuery);

            if (filterQuery.hasClauses()) {
                topQuery.filter(filterQuery);
            }
        }
    }

    protected void buildDefaultFilters(BoolQueryBuilder queryBuilder, String field, Object filterValue) {
        if (filterValue == null) {
            return;
        }
        if (filterValue instanceof List) {
            queryBuilder.filter(QueryBuilders.termsQuery(field, (List<?>) filterValue));
        }
        else {
            queryBuilder.filter(QueryBuilders.termQuery(field, filterValue));
        }
    }

    protected void buildRangeFilters(BoolQueryBuilder boolQueryBuilder, ESInvokeParam invokeParam) {
        Map<String, Object> rangeConfig = invokeParam.getRecallConfig().getRangeFilterConfig();
        if (rangeConfig == null) {
            return;
        }
        for (Map.Entry<String, Object> entry : rangeConfig.entrySet()) {
            String valueStr = String.valueOf(entry.getValue());
            if (LAST_7_DAY.equals(valueStr)) {
                RangeQueryBuilder rangeQueryBuilder = QueryBuilders.rangeQuery(entry.getKey())
                    .from(DateUtils.NumberOfDaysStartUnixTime(7))
                    .to(System.currentTimeMillis());
                boolQueryBuilder.filter(rangeQueryBuilder);
            }
            else if (LAST_30_DAY.equals(valueStr)) {
                RangeQueryBuilder rangeQueryBuilder = QueryBuilders.rangeQuery(entry.getKey())
                    .from(DateUtils.NumberOfDaysStartUnixTime(30))
                    .to(System.currentTimeMillis());
                boolQueryBuilder.filter(rangeQueryBuilder);
            }
            else {
                RangeQueryBuilder rangeQueryBuilder = QueryBuilders.rangeQuery(entry.getKey()).gte(entry.getValue());
                boolQueryBuilder.filter(rangeQueryBuilder);
            }
        }
    }

    protected void buildNestedRangeFilters(BoolQueryBuilder boolQueryBuilder, ESInvokeParam invokeParam) {
        Map<String, Object> nestedRangeMap = invokeParam.getRecallConfig().getNestedRangeFilterConfig();
        if (nestedRangeMap == null) {
            return;
        }
        for (Map.Entry<String, Object> entry : nestedRangeMap.entrySet()) {
            Object value = entry.getValue();
            LogUtil.debug("nested filter:{} {}", entry.getKey(), value);
            if (value instanceof Map) {
                try {
                    ESNestedFilterConfig nestedConfig = ObjectMapperUtils.mapper.convertValue(value,
                            ESNestedFilterConfig.class);
                    LogUtil.debug("nested config:{}", nestedConfig);
                    BoolQueryBuilder tempBuilder = new BoolQueryBuilder();
                    if (FILTER_TYPE_COMMON.equals(nestedConfig.getFilterType())) {
                        if (FILTER_VALUE_CONFIG.equals(nestedConfig.getValueFrom())) {
                            tempBuilder.filter(
                                    QueryBuilders.termsQuery(nestedConfig.cmpKey, nestedConfig.cmpValue.split(",")));
                        }
                        else if (FILTER_VALUE_CONTEXT.equals(nestedConfig.getValueFrom())) {
                            Object reqValue = ProcessContextUtil
                                .getValueFromProcessContext(invokeParam.getProcessContext(), nestedConfig.getCmpValue())
                                .orElse(null);
                            if (reqValue != null) {
                                if (reqValue instanceof String) {
                                    tempBuilder.filter(QueryBuilders.termsQuery(nestedConfig.cmpKey,
                                            ((String) reqValue).split(",")));
                                }
                                else if (reqValue instanceof List) {
                                    tempBuilder
                                        .filter(QueryBuilders.termsQuery(nestedConfig.cmpKey, (List<String>) reqValue));
                                }
                                else {
                                    tempBuilder
                                        .filter(QueryBuilders.termsQuery(nestedConfig.cmpKey, reqValue.toString()));
                                }
                            }
                        }
                        else {
                            throw new RuntimeException("not support filter value type:" + nestedConfig.getCmpValue());
                        }
                    }
                    else if (FILTER_TYPE_RANGE.equals(nestedConfig.getFilterType())) {
                        if (FILTER_VALUE_CONFIG.equals(nestedConfig.getValueFrom())) {
                            long filterValue;
                            if (NOW.equals(nestedConfig.getCmpValue())) {
                                filterValue = System.currentTimeMillis();
                            }
                            else {
                                filterValue = NumberUtils.parseNumber(nestedConfig.getCmpValue(), Long.class);
                            }
                            tempBuilder.filter(QueryBuilders.rangeQuery(nestedConfig.getCmpLeftKey()).lte(filterValue));
                            tempBuilder
                                .filter(QueryBuilders.rangeQuery(nestedConfig.getCmpRightKey()).gte(filterValue));
                        }
                        else if (FILTER_VALUE_CONTEXT.equals(nestedConfig.getCmpValue())) {
                            Object reqValue = ProcessContextUtil
                                .getValueFromProcessContext(invokeParam.getProcessContext(), nestedConfig.getCmpValue())
                                .orElse(null);
                            if (reqValue != null) {
                                Long numberValue;
                                if (reqValue instanceof Number) {
                                    numberValue = ((Number) reqValue).longValue();
                                }
                                else {
                                    numberValue = NumberUtils.parseNumber(reqValue.toString(), Long.class);
                                }
                                tempBuilder
                                    .filter(QueryBuilders.rangeQuery(nestedConfig.getCmpLeftKey()).lte(numberValue));
                                tempBuilder
                                    .filter(QueryBuilders.rangeQuery(nestedConfig.getCmpRightKey()).gte(numberValue));
                            }
                        }
                        else {
                            throw new RuntimeException("not support filter value type:" + nestedConfig.getCmpValue());
                        }
                    }
                    else {
                        throw new RuntimeException("not support nested filter type:" + nestedConfig.getFilterType());
                    }
                    String nestedPath = nestedConfig.getNestedPath();
                    if (StringUtils.isNotBlank(nestedPath)) {
                        NestedQueryBuilder nestedQuery = QueryBuilders.nestedQuery(nestedPath, tempBuilder,
                                ScoreMode.None);
                        boolQueryBuilder.filter(nestedQuery);
                    }
                }
                catch (Exception e) {
                    LogUtil.error("nested filter spell error, {}", value, e);
                    if (TraceUtils.isTraceDebug()) {
                        TraceUtils.addTraceLog("nested filter spell error, %s %s", value, e.getMessage());
                    }
                }
            }
        }
    }

    protected void buildScriptQuery(BoolQueryBuilder topQuery, ESInvokeParam invokeParam) {
        String script = invokeParam.getEsQueryScript();
        if (StringUtils.isNotBlank(script)) {
            Script scriptQuery = new Script(script);
            ScriptQueryBuilder scriptQueryBuilder = QueryBuilders.scriptQuery(scriptQuery);
            topQuery.filter(scriptQueryBuilder);
        }
    }

    protected void buildDistinctQuery(SearchSourceBuilder sourceBuilder, ESInvokeParam invokeParam) {
        if (StringUtils.isNotBlank(invokeParam.getRecallConfig().getDistinctKey())) {
            sourceBuilder.collapse(new CollapseBuilder(invokeParam.getRecallConfig().getDistinctKey()));
        }
    }

    protected void buildFetchFields(SearchSourceBuilder sourceBuilder, ESInvokeParam invokeParam) {
        if (invokeParam.isNeedSource()) {
            List<String> sourceFields = getRequestSourceFields();
            if (sourceFields != null && !sourceFields.isEmpty()) {
                sourceBuilder.fetchSource(sourceFields.toArray(new String[0]), new String[] {});
            }
        }
        if (CollectionUtils.isNotEmpty(invokeParam.getStoredFields())) {
            sourceBuilder.storedFields(invokeParam.getStoredFields());
        }
    }

    protected void buildTimeOut(SearchSourceBuilder sourceBuilder, ESInvokeParam invokeParam) {
        int timeOut = invokeParam.getRecallConfig().getTimeout();
        sourceBuilder.timeout(new TimeValue(timeOut));
    }

    protected void buildSort(SearchSourceBuilder searchSourceBuilder, ESInvokeParam invokeParam) {
        if (invokeParam.getRecallConfig().getFunctionScoreConfig() != null) {
            searchSourceBuilder.sort("_score", SortOrder.DESC);
        }
        else {
            List<ESSortParam> sortParams = invokeParam.getRecallConfig().getSortConfig();
            Opt16.ofNullable(sortParams).ifPresent(t -> t.forEach(o -> {
                if ("asc".equals(o.getSortType())) {
                    searchSourceBuilder.sort(o.getField(), SortOrder.ASC);
                }
                else if ("desc".equals(o.getSortType())) {
                    searchSourceBuilder.sort(o.getField(), SortOrder.DESC);
                }
                else {
                    LogUtil.error("not support asc");
                    if (TraceUtils.isTraceDebug()) {
                        TraceUtils.addTraceLog("not support asc");
                    }
                }
            }));
        }
    }

    protected void triggerToQueryExpansions(ESInvokeParam invokeParam) {
        ESRecallConfig recallConfig = invokeParam.getRecallConfig();
        if (recallConfig == null) {
            return;
        }

        List<TriggerItem> triggerItems = invokeParam.getTriggerItems();
        if (CollectionUtils.isEmpty(triggerItems)) {
            return;
        }

        List<String> triggerKeys = triggerItems.stream().map(TriggerItem::triggerKey).collect(Collectors.toList());
        if (CollectionUtils.isEmpty(triggerKeys)) {
            return;
        }
        invokeParam.setQueryExpansions(triggerKeys);
        LogUtil.info("add trigger filter: {}", triggerKeys);
    }

    @Data
    private static class ESNestedFilterConfig {

        private String nestedPath;

        private String cmpLeftKey;

        private String cmpRightKey;

        private String cmpValue;

        private String cmpKey;

        private String filterType;

        private String valueFrom;

    }

}
