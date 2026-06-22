package com.jd.gie.content.recall.basic.operator.third;

import com.google.common.base.Joiner;
import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.gie.content.recall.basic.model.ESDataSourceConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RecallMonitorUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.graphengine.core.utils.StringUtils;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import com.jd.ump.profiler.CallerInfo;
import com.jd.ump.profiler.proxy.Profiler;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.builder.SearchSourceBuilder;

import java.util.*;
import java.util.stream.Collectors;

@Data
@Slf4j
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
public class SkuCmtESInvoker extends CachedESInvoker {

    private static final String ES_UMP_KEY = "sku.cmt.recall.searchEs";

    private static final String cacheHitUmpKey = "recall.basic.sku.cmt.cache.hit";

    private static final String cacheRequestHitUmpKey = "recall.basic.sku.cmt.cache.req.hit";

    private static final String cacheSizeUmpKey = "recall.basic.sku.cmt.cache.size";

    private static final Joiner LIST_JOINER = Joiner.on(",");

    public SkuCmtESInvoker() {
    }

    public SkuCmtESInvoker(String esSource) {
        super(esSource);
    }

    public SkuCmtESInvoker(ESDataSourceConfig esConfig) {
        super(esConfig);
    }

    @Override
    protected SearchRequest createSearchRequest() {
        if (StringUtils.isEmpty(invokeParam.getIndexName())) {
            throw new RuntimeException(this.getClass().getSimpleName() + " lack indexName");
        }

        triggerToQueryExpansions(getInvokeParam());

        SearchSourceBuilder sourceBuilder = new SearchSourceBuilder();

        if (invokeParam.isNeedSource()) {
            sourceBuilder.fetchSource(invokeParam.getSourceIncludes().toArray(new String[0]), new String[] {});
        }
        if (CollectionUtils.isNotEmpty(invokeParam.getStoredFields())) {
            sourceBuilder.storedFields(invokeParam.getStoredFields());
        }

        BoolQueryBuilder topBoolQuery = QueryBuilders.boolQuery();
        BoolQueryBuilder boolQuery = buildQuery(invokeParam);
        buildFunctionScoreQuery(topBoolQuery, boolQuery, invokeParam);
        buildFilters(topBoolQuery, invokeParam);
        buildRangeFilters(topBoolQuery, invokeParam);
        buildNestedRangeFilters(topBoolQuery, invokeParam);

        sourceBuilder.query(topBoolQuery);
        buildDistinctQuery(sourceBuilder, invokeParam);
        buildFetchFields(sourceBuilder, invokeParam);
        buildTimeOut(sourceBuilder, invokeParam);
        buildSort(sourceBuilder, invokeParam);

        int returnCount = invokeParam.getReturnCount();
        returnCount = returnCount <= 0 ? 1000 : returnCount;
        sourceBuilder.size(returnCount);
        LogUtil.info("search request={}", sourceBuilder.toString());
        return new SearchRequest(invokeParam.getIndexName()).source(sourceBuilder);
    }

    @Override
    protected Opt16<Object> doRequest(SearchRequest request) {
        return Opt16.ofNullable(doSearchES((RestHighLevelClient) getService(), request));
    }

    private List<ESRecallItem> doSearchES(RestHighLevelClient client, SearchRequest searchRequest) {
        CallerInfo info = Profiler
            .registerInfo(RecallMonitorUtils.getEnvUmpKey(ES_UMP_KEY + "." + ContextUtils.getNodeId()));
        SearchResponse searchResponse;
        searchRequest.allowPartialSearchResults(true);
        try {
            searchResponse = client.search(searchRequest, RequestOptions.DEFAULT);
        }
        catch (Exception e) {
            Profiler.functionError(info);
            String errorMsg = String.format("调用失败, es query:%s %s", searchRequest, e.getMessage());
            LogUtil.error(errorMsg, e);
            throw new RuntimeException(errorMsg);
        }
        finally {
            Profiler.registerInfoEnd(info);
        }
        List<ESRecallItem> items = new ArrayList<>();
        if (searchResponse != null) {
            parseResult(searchResponse, items);
        }
        return items;
    }

    @Override
    protected BoolQueryBuilder buildQuery(ESInvokeParam invokeParam) {
        return super.buildQuery(invokeParam);
    }

    @Override
    protected void buildFunctionScoreQuery(BoolQueryBuilder topBoolQuery, BoolQueryBuilder boolQuery,
            ESInvokeParam invokeParam) {
        super.buildFunctionScoreQuery(topBoolQuery, boolQuery, invokeParam);
    }

    @Override
    protected String getCacheHitUmpKey() {
        return cacheHitUmpKey;
    }

    @Override
    protected String getCacheSizeUmpKey() {
        return cacheSizeUmpKey;
    }

    @Override
    protected String getCacheRequestHitUmpKey() {
        return cacheRequestHitUmpKey;
    }

    protected void parseResult(SearchResponse searchResponse, List<ESRecallItem> items) {
        SearchHit[] searchHits = searchResponse.getHits().getHits();
        if (searchHits.length == 0) {
            return;
        }
        logSearchHit(searchHits);
        items.addAll(Arrays.stream(searchHits).map(hit -> {
            try {
                Map<String, Object> objectMap = hit.getSourceAsMap();
                LogUtil.debug("es result:{}", Joiner.on("&").withKeyValueSeparator("=").join(objectMap));
                ESRecallItem item = new ESRecallItem();
                String itemId = (String) objectMap.getOrDefault(invokeParam.getPkField(), null);
                if (StringUtils.isEmpty(itemId)) {
                    LogUtil.warn("es result {} is empty", invokeParam.getPkField());
                    return null;
                }
                item.itemKey(itemId);
                Double score = (Double) objectMap.getOrDefault("score", 0.0);
                item.matchScore(score);
                fillItemExtData(objectMap, item, null);
                return item;
            }
            catch (Exception e) {
                LogUtil.error("parse result error", e);
            }
            return null;
        }).filter(Objects::nonNull).collect(Collectors.toList()));
    }

    private static void logSearchHit(SearchHit[] searchHits) {
        LogUtil.info("searchHits size=:{}", searchHits.length);
    }

}
