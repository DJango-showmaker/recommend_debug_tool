package com.jd.gie.content.recall.basic.operator.third;

import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.gie.content.recall.basic.model.ESDataSourceConfig;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.jsf.gd.util.StringUtils;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.search.builder.SearchSourceBuilder;

import java.util.List;

@Data
@Slf4j
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
public class CommonTriggerESInvoker extends CachedESInvoker {

    public String cacheHitUmpKey = null;

    public String cacheRequestHitUmpKey = null;

    public String cacheSizeUmpKey = null;

    public CommonTriggerESInvoker(String esSource) {
        super(esSource);
    }

    public CommonTriggerESInvoker(ESDataSourceConfig esConfig) {
        super(esConfig);
    }

    public void setCacheHitUmpKey(String cacheHitUmpKey) {
        this.cacheHitUmpKey = cacheHitUmpKey;
    }

    public void setCacheRequestHitUmpKey(String cacheRequestHitUmpKey) {
        this.cacheRequestHitUmpKey = cacheRequestHitUmpKey;
    }

    public void setCacheSizeUmpKey(String cacheSizeUmpKey) {
        this.cacheSizeUmpKey = cacheSizeUmpKey;
    }

    @Override
    protected String getCacheHitUmpKey() {
        return cacheHitUmpKey;
    }

    @Override
    protected String getCacheSizeUmpKey() {
        return cacheRequestHitUmpKey;
    }

    @Override
    protected String getCacheRequestHitUmpKey() {
        return cacheSizeUmpKey;
    }

    @Override
    public Opt16<List<ESRecallItem>> doInvoke() {
        if (Boolean.TRUE.equals(getInvokeParam().getRecallConfig().getIsTriggerRequired())
                && CollectionUtils.isEmpty(getInvokeParam().getTriggerItems())) {
            LogUtil.warn("{} trigger required but empty", ContextUtils.getNodeId());
            return Opt16.empty();
        }
        return super.doInvoke();
    }

    @Override
    protected SearchRequest createSearchRequest() {
        if (StringUtils.isEmpty(getInvokeParam().getIndexName())) {
            throw new RuntimeException(this.getClass().getSimpleName() + " lack indexName");
        }

        triggerToQueryExpansions(getInvokeParam());
        SearchSourceBuilder sourceBuilder = new SearchSourceBuilder();
        BoolQueryBuilder topBoolQuery = QueryBuilders.boolQuery();
        BoolQueryBuilder boolQuery = buildQuery(getInvokeParam());
        buildFunctionScoreQuery(topBoolQuery, boolQuery, getInvokeParam());
        buildFilters(topBoolQuery, getInvokeParam());
        buildRangeFilters(topBoolQuery, getInvokeParam());
        buildNestedRangeFilters(topBoolQuery, getInvokeParam());
        buildScriptQuery(topBoolQuery, getInvokeParam());
        sourceBuilder.query(topBoolQuery);
        buildDistinctQuery(sourceBuilder, getInvokeParam());
        buildFetchFields(sourceBuilder, getInvokeParam());
        buildTimeOut(sourceBuilder, getInvokeParam());
        buildSort(sourceBuilder, getInvokeParam());

        int returnCount = getInvokeParam().getReturnCount();
        returnCount = returnCount <= 0 ? 10 : returnCount;
        sourceBuilder.size(returnCount);
        LogUtil.debug("{} {} search request={}", ContextUtils.getNodeId(), this.getClass().getSimpleName(),
                sourceBuilder);
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog(sourceBuilder.toString());
        }
        return new SearchRequest(getInvokeParam().getIndexName()).source(sourceBuilder);
    }

}
