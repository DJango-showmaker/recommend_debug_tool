package com.jd.gie.content.recall.basic.operator.third;

import cn.hutool.core.lang.Pair;
import com.google.common.base.Joiner;
import com.google.common.collect.Maps;
import com.jd.fastjson.JSON;
import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.gie.content.recall.basic.model.data.LiveInterestDOS.*;
import com.jd.gie.content.recall.basic.model.ESDataSourceConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.ObjectMapperUtils;
import com.jd.gie.content.recall.basic.operator.utils.RecallMonitorUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.graphengine.core.utils.StringUtils;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import com.jd.ump.profiler.CallerInfo;
import com.jd.ump.profiler.proxy.Profiler;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import one.util.streamex.StreamEx;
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
public class LiveActivityESInvoker extends CachedESInvoker {

    private static final Random random = new Random(System.currentTimeMillis());

    private static final String ES_UMP_KEY = "live.activity.recall.searchEs";

    private static final String cacheHitUmpKey = "recall.basic.live.activity.cache.hit";

    private static final String cacheRequestHitUmpKey = "recall.basic.live.activity.cache.req.hit";

    private static final String cacheSizeUmpKey = "recall.basic.live.activity.cache.size";

    private static final Joiner LIST_JOINER = Joiner.on(",");

    public LiveActivityESInvoker() {
    }

    public LiveActivityESInvoker(String esSource) {
        super(esSource);
    }

    public LiveActivityESInvoker(ESDataSourceConfig esConfig) {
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
            if ("wan8".equals(invokeParam.getRecallConfig().getActivityType())) {
                parseWan8Result(searchResponse, items);
            }
            else if ("limitPrice".equals(invokeParam.getRecallConfig().getActivityType())) {
                parseLimitPriceResult(searchResponse, items);
            }
            else if ("limitGift".equals(invokeParam.getRecallConfig().getActivityType())) {
                parseLimitGiftResult(searchResponse, items);
            }
            else if ("redPacketStorm".equals(invokeParam.getRecallConfig().getActivityType())) {
                parseRedPacketStormResult(searchResponse, items);
            }
            else if ("goodsLottery".equals(invokeParam.getRecallConfig().getActivityType())) {
                parseGoodsLotteryResult(searchResponse, items);
            }
            else if ("ttlhb".equals(invokeParam.getRecallConfig().getActivityType())) {
                parsePlatActivityResult(searchResponse, items);
            }
            else if ("platRedPacket".equals(invokeParam.getRecallConfig().getActivityType())) {
                parsePlatActivityResult(searchResponse, items);
            }
            else if ("flashSale".equals(invokeParam.getRecallConfig().getActivityType())) {
                parseFlashSaleResult(searchResponse, items);
            }
            else {
                parseDefaultResult(searchResponse, items);
            }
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

    protected void parseDefaultResult(SearchResponse searchResponse, List<ESRecallItem> items) {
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
                String vid = (String) objectMap.getOrDefault(invokeParam.getPkField(), null);
                if (StringUtils.isEmpty(vid)) {
                    LogUtil.warn("es result {} is empty", invokeParam.getPkField());
                    return null;
                }
                item.itemKey(vid);
                Double score = (Double) objectMap.getOrDefault("score", 0.0);
                item.matchScore(score);
                Object tempObj = Opt16.ofNullable(invokeParam.getRecallConfig().getSkuFieldName())
                    .map(objectMap::get)
                    .orElse(null);
                List<String> skus = null;
                if (tempObj != null) {
                    if (tempObj instanceof List) {
                        skus = (List<String>) tempObj;
                    }
                    else {
                        skus = Collections.singletonList(tempObj.toString());
                    }
                }
                if (CollectionUtils.isEmpty(skus)) {
                    return null;
                }
                fillItemExtData(objectMap, item, skus);
                return item;
            }
            catch (Exception e) {
                LogUtil.error("parse result error", e);
            }
            return null;
        }).filter(Objects::nonNull).collect(Collectors.toList()));
    }

    protected void parseLimitGiftResult(SearchResponse searchResponse, List<ESRecallItem> items) {
        SearchHit[] searchHits = searchResponse.getHits().getHits();
        if (searchHits.length == 0) {
            return;
        }
        logSearchHit(searchHits);
        long curTS = System.currentTimeMillis();
        List<ESRecallItem> giftItems = Arrays.stream(searchHits).map(hit -> {
            try {
                Map<String, Object> objectMap = hit.getSourceAsMap();
                ESRecallItem item = new ESRecallItem();
                String vid = (String) objectMap.get(invokeParam.getRecallConfig().getPkField());
                item.itemKey(vid);
                item.matchScore(hit.getScore() * 1.0);
                LimitGiftLiveModel liveModel = ObjectMapperUtils.mapper.convertValue(objectMap,
                        LimitGiftLiveModel.class);
                LogUtil.info("limit gift liveModel:{}", JSON.toJSONString(liveModel));
                List<String> skuList = null;
                if (liveModel != null) {
                    if (liveModel.getLimit_gift_skus() != null
                            && CollectionUtils.isNotEmpty(liveModel.getLimit_gift_skus().getSkuList())) {
                        List<String> validSkus = liveModel.getLimit_gift_skus().getSkuList().stream().filter(x -> {
                            long start = x.getPromotionStart();
                            long end = x.getPromotionEnd();
                            return start <= curTS && end >= curTS;
                        }).map(EntityGiftSku::getSku).filter(Objects::nonNull).collect(Collectors.toList());

                        if (CollectionUtils.isNotEmpty(validSkus)) {
                            skuList = validSkus;
                            LogUtil.debug("limit gift sku:{}", LIST_JOINER.join(validSkus));
                        }
                        else {
                            return null;
                        }
                    }
                }
                if (skuList == null) {
                    LogUtil.error("limit gift skuList empty, {}", objectMap);
                    return null;
                }
                fillItemExtData(objectMap, item, skuList);
                return item;
            }
            catch (Exception e) {
                LogUtil.error("parse result error", e);
                return null;
            }
        }).filter(Objects::nonNull).collect(Collectors.toList());
        items.addAll(giftItems);
    }

    protected void parseLimitPriceResult(SearchResponse searchResponse, List<ESRecallItem> items) {
        SearchHit[] searchHits = searchResponse.getHits().getHits();
        if (searchHits.length == 0) {
            return;
        }
        logSearchHit(searchHits);
        long curTS = System.currentTimeMillis();
        List<ESRecallItem> limitPriceItems = Arrays.stream(searchHits).map(hit -> {
            try {
                Map<String, Object> objectMap = hit.getSourceAsMap();
                LogUtil.info("sourceMap:{}", JSON.toJSONString(objectMap));
                ESRecallItem item = new ESRecallItem();
                String vid = (String) objectMap.get(invokeParam.getRecallConfig().getPkField());
                item.itemKey(vid);
                item.matchScore(hit.getScore() * 1.0);

                LimitPriceLiveModel liveModel = ObjectMapperUtils.mapper.convertValue(objectMap,
                        LimitPriceLiveModel.class);
                LogUtil.info("limit price liveModel:{}", JSON.toJSONString(liveModel));
                List<String> skuList = null;
                if (liveModel != null) {
                    if (liveModel.getLimit_sku_info() != null
                            && CollectionUtils.isNotEmpty(liveModel.getLimit_sku_info().getLimitSkuList())) {
                        List<String> validSkus = liveModel.getLimit_sku_info().getLimitSkuList().stream().filter(x -> {
                            long start = x.getPromotionStart();
                            long end = x.getPromotionEnd();
                            return start <= curTS && end >= curTS;
                        }).map(EntityLimitSku::getSku).filter(Objects::nonNull).collect(Collectors.toList());

                        if (CollectionUtils.isNotEmpty(validSkus)) {
                            skuList = validSkus;
                            LogUtil.info("limit price sku:{}", LIST_JOINER.join(validSkus));
                        }
                        else {
                            return null;
                        }
                    }
                    if (skuList == null) {
                        LogUtil.error("limit price skuList empty, {}", objectMap);
                        return null;
                    }
                    fillItemExtData(objectMap, item, skuList);
                    return item;
                }
                return null;
            }
            catch (Exception e) {
                LogUtil.error("parse result error", e);
                return null;
            }
        }).filter(Objects::nonNull).collect(Collectors.toList());
        items.addAll(limitPriceItems);
    }

    protected void parseWan8Result(SearchResponse searchResponse, List<ESRecallItem> items) {
        SearchHit[] searchHits = searchResponse.getHits().getHits();
        if (searchHits.length == 0) {
            return;
        }
        logSearchHit(searchHits);
        long curTS = System.currentTimeMillis();
        List<ESRecallItem> limitPriceItems = Arrays.stream(searchHits).map(hit -> {
            try {
                Map<String, Object> objectMap = hit.getSourceAsMap();
                ESRecallItem item = new ESRecallItem();
                String vid = (String) objectMap.get(invokeParam.getRecallConfig().getPkField());
                item.itemKey(vid);
                item.matchScore(hit.getScore() * 1.0);
                Wan8LiveModel liveModel = ObjectMapperUtils.mapper.convertValue(objectMap, Wan8LiveModel.class);
                LogUtil.info("wan8 liveModel:{}", JSON.toJSONString(liveModel));
                List<String> skuList = null;
                if (liveModel != null && liveModel.getWan8_tag_info() != null) {
                    if (CollectionUtils.isNotEmpty(liveModel.getWan8_tag_info().getWan8SkuInfo())) {
                        List<String> validSkus = liveModel.getWan8_tag_info()
                            .getWan8SkuInfo()
                            .stream()
                            .filter(skuInfo -> skuInfo.getDeleted() == 0 && skuInfo.getTagFlag() == 1
                                    && skuInfo.getBeginTime() <= curTS && skuInfo.getEndTime() >= curTS)
                            .map(Wan8SkuInfo::getSkuId)
                            .filter(Objects::nonNull)
                            .collect(Collectors.toList());

                        if (CollectionUtils.isNotEmpty(validSkus)) {
                            skuList = validSkus;
                            LogUtil.info("wan8 sku:{}", LIST_JOINER.join(validSkus));
                        }
                        else {
                            return null;
                        }
                    }
                    if (skuList == null) {
                        LogUtil.error("wan8 skuList empty, {}", objectMap);
                        return null;
                    }
                    fillItemExtData(objectMap, item, skuList);
                    return item;
                }
                return null;
            }
            catch (Exception e) {
                LogUtil.error("parse result error", e);
                return null;
            }
        }).filter(Objects::nonNull).collect(Collectors.toList());
        items.addAll(limitPriceItems);
    }

    protected void parseRedPacketStormResult(SearchResponse searchResponse, List<ESRecallItem> items) {
        SearchHit[] searchHits = searchResponse.getHits().getHits();
        if (searchHits.length == 0) {
            return;
        }
        logSearchHit(searchHits);
        long curTS = System.currentTimeMillis();
        List<ESRecallItem> itemList = Arrays.stream(searchHits).map(hit -> {
            try {
                Map<String, Object> objectMap = hit.getSourceAsMap();
                ESRecallItem item = new ESRecallItem();
                String vid = (String) objectMap.get(invokeParam.getRecallConfig().getPkField());
                item.itemKey(vid);
                item.matchScore(hit.getScore() * 1.0);

                RedPacketStormLiveModel liveModel = ObjectMapperUtils.mapper.convertValue(objectMap,
                        RedPacketStormLiveModel.class);
                LogUtil.info("red packet storm liveModel:{}", JSON.toJSONString(liveModel));
                List<String> skuList = null;
                if (liveModel != null && liveModel.getActivity_info_storm() != null) {
                    Long startTime = Opt16.ofNullable(liveModel.getActivity_info_storm().getExt())
                        .map(RedPacketExtInfo::getStartTime)
                        .orElse(null);
                    Long endTime = Opt16.ofNullable(liveModel.getActivity_info_storm().getExt())
                        .map(RedPacketExtInfo::getEndTime)
                        .orElse(null);
                    if (startTime != null && endTime != null) {
                        if (startTime <= curTS && endTime > curTS) {
                            skuList = liveModel.getSkus();
                        }
                        else {
                            return null;
                        }
                    }
                    if (skuList == null) {
                        LogUtil.error("red packet storm skuList empty, {}", objectMap);
                        return null;
                    }
                    fillItemExtData(objectMap, item, skuList);
                    return item;
                }
                return null;
            }
            catch (Exception e) {
                LogUtil.error("parse result error", e);
                return null;
            }
        }).filter(Objects::nonNull).collect(Collectors.toList());
        items.addAll(itemList);
    }

    protected void parseGoodsLotteryResult(SearchResponse searchResponse, List<ESRecallItem> items) {
        SearchHit[] searchHits = searchResponse.getHits().getHits();
        if (searchHits.length == 0) {
            return;
        }
        logSearchHit(searchHits);
        long curTS = System.currentTimeMillis();
        List<ESRecallItem> itemList = Arrays.stream(searchHits).map(hit -> {
            try {
                Map<String, Object> objectMap = hit.getSourceAsMap();
                ESRecallItem item = new ESRecallItem();
                String vid = (String) objectMap.get(invokeParam.getRecallConfig().getPkField());
                item.itemKey(vid);
                item.matchScore(hit.getScore() * 1.0);

                GoodsLotteryLiveModel liveModel = ObjectMapperUtils.mapper.convertValue(objectMap,
                        GoodsLotteryLiveModel.class);
                LogUtil.info("red packet storm liveModel:{}", JSON.toJSONString(liveModel));
                List<String> skuList = null;
                if (liveModel != null && liveModel.getActivity_info_lottery() != null) {
                    Long startTime = Opt16.ofNullable(liveModel.getActivity_info_lottery().getExt())
                        .map(RedPacketExtInfo::getStartTime)
                        .orElse(null);
                    Long endTime = Opt16.ofNullable(liveModel.getActivity_info_lottery().getExt())
                        .map(RedPacketExtInfo::getEndTime)
                        .orElse(null);
                    if (startTime != null && endTime != null) {
                        if (startTime <= curTS && endTime > curTS) {
                            skuList = liveModel.getSkus();
                        }
                        else {
                            return null;
                        }
                    }
                    if (skuList == null) {
                        LogUtil.error("goods lottery skuList empty, {}", objectMap);
                        return null;
                    }
                    fillItemExtData(objectMap, item, skuList);
                    return item;
                }
                return null;
            }
            catch (Exception e) {
                LogUtil.error("parse result error", e);
                return null;
            }
        }).filter(Objects::nonNull).collect(Collectors.toList());
        items.addAll(itemList);
    }

    protected void parsePlatActivityResult(SearchResponse searchResponse, List<ESRecallItem> items) {
        SearchHit[] searchHits = searchResponse.getHits().getHits();
        if (searchHits.length == 0) {
            return;
        }
        logSearchHit(searchHits);
        Long curTS = System.currentTimeMillis();
        List<ESRecallItem> itemList = Arrays.stream(searchHits).map(hit -> {
            try {
                Map<String, Object> objectMap = hit.getSourceAsMap();
                ESRecallItem item = new ESRecallItem();
                String vid = (String) objectMap.get(invokeParam.getRecallConfig().getPkField());
                item.itemKey(vid);
                item.matchScore(hit.getScore() * 1.0);

                PLATActivityLiveModel liveModel = ObjectMapperUtils.mapper.convertValue(objectMap,
                        PLATActivityLiveModel.class);
                LogUtil.info("plat activity liveModel:{}", JSON.toJSONString(liveModel));
                String activityType = liveModel.getActivityType();
                if ("1".equals(activityType)) {
                    // TTLHB
                    return parseTTLHBResult(objectMap, liveModel, curTS, item);
                }
                else if ("2".equals(activityType)) {
                    // platform red packet
                    return parsePlatRedPacketResult(objectMap, liveModel, curTS, item);
                }
                else {
                    LogUtil.error("not support activity type:{} {}", activityType, invokeParam.getInvokeNodeId());
                }
                return null;
            }
            catch (Exception e) {
                LogUtil.error("parse result error", e);
                return null;
            }
        }).filter(Objects::nonNull).collect(Collectors.toList());
        items.addAll(itemList);
    }

    private ESRecallItem parseTTLHBResult(Map<String, Object> objectMap, PLATActivityLiveModel model, Long curTS,
            ESRecallItem item) {
        if (model != null && CollectionUtils.isNotEmpty(model.getLuckBagList())) {
            Long startTime = model.getStartTime();
            List<String> skuList = null;
            Long endTime = model.getEndTime();
            if (startTime != null && endTime != null) {
                if (startTime <= curTS && endTime > curTS) {
                    // fake sku id
                    skuList = List.of("10000");
                }
                else {
                    skuList = List.of("10000");
                    // return null;
                }
            }
            fillItemExtData(objectMap, item, skuList);
            return item;
        }
        return null;
    }

    private ESRecallItem parsePlatRedPacketResult(Map<String, Object> objectMap, PLATActivityLiveModel model,
            Long curTS, ESRecallItem item) {
        if (model != null && CollectionUtils.isNotEmpty(model.getPlatPacketPopUpList())) {
            Long startTime = model.getStartTime();
            List<String> skuList = null;
            Long endTime = model.getEndTime();
            List<PlatActivityDTO> popUpList = null;
            if (startTime != null && endTime != null) {
                if (startTime <= curTS && endTime > curTS) {
                    if (CollectionUtils.isNotEmpty(model.getPlatPacketPopUpList())) {
                        popUpList = model.getPlatPacketPopUpList().stream().filter(x -> {
                            Long innerStartTime = x.getStartTime();
                            Long innerEndTime = x.getEndTime();
                            if (innerStartTime != null && innerEndTime != null && innerStartTime <= curTS
                                    && innerEndTime > curTS) {
                                return "ALL".equals(x.getActivityChannel()) || "1".equals(x.getActivityChannel());
                            }
                            else {
                                return true;
                            }
                        }).collect(Collectors.toList());
                        // fake sku id
                        skuList = List.of("10000");
                    }
                }
                else {
                    skuList = List.of("10000");
                }
            }
            if (CollectionUtils.isEmpty(popUpList)) {
                return null;
            }
            fillItemExtData(objectMap, item, skuList);
            item.extData().put("platPacketPopUpList", popUpList);
            return item;
        }
        return null;
    }

    protected void parseFlashSaleResult(SearchResponse searchResponse, List<ESRecallItem> items) {
        SearchHit[] searchHits = searchResponse.getHits().getHits();
        if (searchHits.length == 0) {
            return;
        }
        logSearchHit(searchHits);
        Object reqCategoryIds = ProcessContextUtil
            .getValueFromProcessContext(invokeParam.getProcessContext(), "cid1Filter")
            .get();
        List<String> reqCategoryList;
        if (reqCategoryIds != null) {
            if (reqCategoryIds instanceof List) {
                reqCategoryList = ((List<?>) reqCategoryIds).stream()
                    .map(Object::toString)
                    .collect(Collectors.toList());
            }
            else {
                reqCategoryList = Arrays.asList(reqCategoryIds.toString().split(","));
            }
        }
        else {
            reqCategoryList = null;
        }

        List<ESRecallItem> itemList = Arrays.stream(searchHits).map(hit -> {
            try {
                Map<String, Object> objectMap = hit.getSourceAsMap();
                String vid = (String) objectMap.get(invokeParam.getRecallConfig().getPkField());
                LivePriceFlashDownModel liveModel = ObjectMapperUtils.mapper.convertValue(objectMap,
                        LivePriceFlashDownModel.class);
                if (liveModel == null || liveModel.getFlash_sale_sku_info() == null) {
                    return null;
                }
                ESRecallItem item = new ESRecallItem();
                item.itemKey(vid);
                item.matchScore(hit.getScore() * 1.0);
                List<String> skuList = filterFlashSaleSkus(liveModel, reqCategoryList, item);
                if (skuList.isEmpty()) {
                    LogUtil.warn("flash sale skuList empty, {}", objectMap);
                    return null;
                }
                fillItemExtData(objectMap, item, skuList);
                return item;
            }
            catch (Exception e) {
                LogUtil.error("parse result error", e);
                return null;
            }
        }).filter(Objects::nonNull).collect(Collectors.toList());
        Map<String, String> fieldMapping = invokeParam.getRecallConfig().getFieldMapping();
        String mappingKey;
        if (fieldMapping != null && fieldMapping.containsKey("sku")) {
            mappingKey = fieldMapping.get("sku");
        }
        else {
            mappingKey = "sku";
        }
        itemList = itemList.stream().flatMap(item -> {
            Object obj = item.extData().get(mappingKey);
            if (obj instanceof List) {
                Map<String, String> skuCategory = (Map<String, String>) item.extData().remove("skuCategory");
                item.extData().remove(mappingKey);
                return ((List<?>) obj).stream().map(o -> {
                    ESRecallItem newItem = new ESRecallItem();
                    newItem.itemKey(item.itemKey());
                    newItem.matchScore(item.matchScore());
                    newItem.extData().putAll(item.extData());
                    newItem.extData().put(mappingKey, o);
                    if (skuCategory != null) {
                        newItem.extData().put("categoryId", skuCategory.get(o.toString()));
                    }
                    return newItem;
                });
            }
            else {
                return StreamEx.of(item);
            }
        }).collect(Collectors.toList());
        items.addAll(itemList);
    }

    private List<String> filterFlashSaleSkus(LivePriceFlashDownModel liveModel, List<String> reqCategoryList,
            ESRecallItem item) {
        List<Pair<String, String>> result = liveModel.getFlash_sale_sku_info()
            .stream()
            .filter(t -> t.getSku() != null)
            .filter(t -> reqCategoryList == null
                    || (t.getCategoryId() != null && reqCategoryList.contains(t.getCategoryId())))
            .map(x -> Pair.of(x.getSku(), Opt16.ofNullable(x.getCategoryId()).orElse("")))
            .collect(Collectors.toList());
        if (result.isEmpty()) {
            return new ArrayList<>();
        }
        if (item.extData() == null) {
            item.extData(Maps.newHashMap());
        }
        item.extData()
            .put("skuCategory",
                    result.stream().collect(Collectors.toMap(Pair::getKey, Pair::getValue, (v1, v2) -> v1)));
        return result.stream().map(Pair::getKey).collect(Collectors.toList());
    }

    private static void logSearchHit(SearchHit[] searchHits) {
        LogUtil.info("searchHits size=:{}", searchHits.length);
    }

}
