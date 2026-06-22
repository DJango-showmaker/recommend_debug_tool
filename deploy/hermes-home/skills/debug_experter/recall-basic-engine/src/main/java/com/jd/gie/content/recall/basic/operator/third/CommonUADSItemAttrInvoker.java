package com.jd.gie.content.recall.basic.operator.third;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.protobuf.AbstractMessage;
import com.google.protobuf.Descriptors;
import com.google.protobuf.InvalidProtocolBufferException;
import com.jd.datacenter.api.ItemDataService;
import com.jd.datacenter.model.proto.item.HuangLiuDaShouSkuFeatureInfoProto;
import com.jd.datacenter.model.proto.item.ItemInfoProto;
import com.jd.datacenter.model.proto.item.ItemServiceRequestProto;
import com.jd.datacenter.model.proto.item.MarketChannelSkuFeatureInfoProto;
import com.jd.gie.content.recall.basic.model.data.ItemFeatureListConfig;
import com.jd.gie.content.recall.basic.model.data.SingleFeatureConfig;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.framework.common.mertrics.MertricHolder;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.Constants;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.jsf.gd.error.ClientTimeoutException;
import com.jd.jsf.gd.error.RpcException;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.repo.jimdbDataTool.util.CompletableFutureExpandUtils;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

@Data
@Slf4j
public class CommonUADSItemAttrInvoker extends
        AbstractItemFeatureInvoker<List<List<Long>>, Map<Long, Map<String, Object>>, Map<Long, Map<String, Object>>> {

    protected static final String batchRequestUmpKey = "recall.basic.common.item.attr.batch.request";

    protected static final String allRequestUmpKey = "recall.basic.common.item.attr.all.request";

    protected static final String requestUmpKey = "recall.basic.common.item.attr.request";

    protected static final String doRequestUmpKey = "recall.basic.common.item.attr.doRequest";

    protected static final String doRequestItemCountUmpKey = "recall.basic.common.item.attr.single.size";

    protected static final String cacheHitUmpKey = "recall.basic.common.item.attr.cache.hit";

    protected static final String cacheHitRequestUmpKey = "recall.basic.common.item.attr.cache.req.hit";

    protected static final String cacheSizeUmpKey = "recall.basic.common.item.attr.cache.size";

    protected static final String useNewCacheUmpKey = "recall.basic.common.item.attr.use.new.cache";

    protected CommonRecallConfig recallConfig;

    protected ItemFeatureListConfig itemFeatureListConfig;

    protected List<Long> itemIds;

    protected int defaultTimeout = 40;

    protected int defaultBatchSize = 300;

    public CommonUADSItemAttrInvoker() {
        super();
    }

    public CommonUADSItemAttrInvoker(String source) {
        super(source);
    }

    @Override
    public List<List<Long>> requestParse() {
        return new ArrayList<>(CollUtil.split(itemIds,
                Opt16.ofNullable(recallConfig.getBatchSize()).filter(t -> t > 0).orElse(defaultBatchSize)));
    }

    @NotNull
    private ItemServiceRequestProto.ItemServiceRequest newItemServiceRequest(List<Long> list) {
        ItemServiceRequestProto.ItemServiceRequest.Builder builder = ItemServiceRequestProto.ItemServiceRequest
            .newBuilder();
        if (StringUtils.isNotEmpty(getToken())) {
            builder.setToken(getToken());
        }
        else {
            builder.setClientId(getClientId()).setPosId(getPosId());
        }
        if (recallConfig == null || itemFeatureListConfig == null) {
            throw new RuntimeException("common uads item attr config is null");
        }

        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(doRequestItemCountUmpKey + "." + itemTypeStr),
                ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()));
        watcher.closeWithElapsedTime(list.size(), TimeUnit.MILLISECONDS);
        watcher.close();

        buildFeatureRequest(builder, itemFeatureListConfig);
        builder.setItemType(itemFeatureListConfig.getItemType());
        return builder.setErrorPolicy(ItemServiceRequestProto.ErrorPolicy.IGNORE)
            .addAllItemId(list.stream()
                .map(itemId -> ItemServiceRequestProto.ItemId.newBuilder().setInt64Val(itemId).build())
                .collect(Collectors.toList()))
            .build();
    }

    private void buildFeatureRequest(ItemServiceRequestProto.ItemServiceRequest.Builder builder,
            ItemFeatureListConfig featureList) {
        builder.addReqFieldInfo(ItemServiceRequestProto.ReqFieldInfo.newBuilder()
            .setLevelOneFieldId(featureList.getLevelOneId())
            .addAllLevelTwoField(featureList.getFeatureList()
                .stream()
                .map(this::buildLevelTwoField)
                .filter(Objects::nonNull)
                .collect(Collectors.toList()))
            .build());
    }

    private ItemServiceRequestProto.Field buildLevelTwoField(SingleFeatureConfig config) {
        if (config == null || config.getLevelTwoId() == null || config.getFeatureName() == null) {
            return null;
        }
        else {
            return ItemServiceRequestProto.Field.newBuilder().setFieldId(config.getLevelTwoId()).build();
        }
    }

    @Override
    public Opt16<Map<Long, Map<String, Object>>> invoke(List<List<Long>> itemIdsList) {
        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MertricHolder callerInfo = MertricProvider.registerInfo(
                RecallMonitorUtils.getEnvUmpKey(batchRequestUmpKey + "." + itemTypeStr), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        MertricHolder newCacheCallerInfo = MertricProvider.registerInfo(
                RecallMonitorUtils.getEnvUmpKey(useNewCacheUmpKey + "." + itemTypeStr), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()), MetricTag.of("isNew", "0"));
        int timeout = Opt16.ofNullable(recallConfig.getTimeout()).orElse(defaultTimeout);
        List<CompletableFuture<Map<Long, Map<String, Object>>>> itemServiceRespList = itemIdsList.stream()
            .map(itemIds -> CompletableFuture.supplyAsync(() -> getSourceItemAttrResult(itemIds), executor))
            .map(cf -> CompletableFutureExpandUtils.orTimeout(cf, timeout, TimeUnit.MILLISECONDS))
            .collect(Collectors.toList());
        try {
            CompletableFuture.allOf(itemServiceRespList.toArray(new CompletableFuture[] {}))
                .get(timeout, TimeUnit.MILLISECONDS);
        }
        catch (Exception e) {
            MertricProvider.scopeFunctionError(callerInfo);
            if (e instanceof TimeoutException) {
                LogUtil.warn("{} {} batch task error, timeout={}, {}", ContextUtils.getNodeId(),
                        ContextUtils.getGraphId(), timeout, e.getMessage());
            }
            else {
                LogUtil.warn("{} {} batch task error", ContextUtils.getNodeId(), ContextUtils.getGraphId(), e);
            }
        }
        finally {
            MertricProvider.scopeEnd(callerInfo);
            MertricProvider.scopeEnd(newCacheCallerInfo);
        }
        return Opt16.ofNullable(itemServiceRespList.stream().map(cf -> {
            if (cf == null) {
                return null;
            }
            try {
                return cf.get();
            }
            catch (Exception e) {
                LogUtil.warn("{} {} get item service result error", ContextUtils.getNodeId(), ContextUtils.getGraphId(),
                        e);
                return null;
            }
        })
            .filter(Objects::nonNull)
            .flatMap(map -> map.entrySet().stream())
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (existing, replacement) -> replacement)));
    }

    protected Map<Long, Map<String, Object>> getSourceItemAttrResult(List<Long> itemIds) {
        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MertricHolder oneCallerInfo = MertricProvider
            .registerInfo(RecallMonitorUtils.getEnvUmpKey(requestUmpKey + "." + itemTypeStr));
        try {
            if (itemFeatureListConfig.getCacheConfig() != null) {
                CommonCacheWrapper<Long, Map<String, Object>> cache = CommonCacheFactory.getInstance()
                    .getCache(itemFeatureListConfig.getCacheConfig());
                if (null == cache) {
                    return getItemAttrResult(itemIds);
                }
                else {
                    List<Integer> reqCacheStats = new ArrayList<>();
                    reqCacheStats.add(itemIds.size());
                    List<Long> noCacheKeysWrapper = new ArrayList<>();
                    Map<Long, Map<String, Object>> valueMap = cache.getAll(itemIds, noKeys -> {
                        List<Long> currentNoCacheKeys = Lists.newArrayList(noKeys);
                        noCacheKeysWrapper.addAll(currentNoCacheKeys);
                        return getItemAttrResult(currentNoCacheKeys);
                    });
                    reqCacheStats.add(noCacheKeysWrapper.size());
                    long size = cache.estimatedSize();
                    reqCacheStats.add(Math.toIntExact(size));
                    LogUtil.debug("{} cached key count:{}", itemFeatureListConfig.getItemType().name(),
                            itemIds.stream().filter(x -> !noCacheKeysWrapper.contains(x)).count());
                    LogUtil.debug("{} query key count:{}", itemFeatureListConfig.getItemType().name(),
                            noCacheKeysWrapper.size());
                    MonitorUtils.reportCacheHit(reqCacheStats, cacheHitUmpKey + "." + itemTypeStr,
                            cacheSizeUmpKey + "." + itemTypeStr);
                    return valueMap;
                }
            }
            else {
                return getItemAttrResult(itemIds);
            }
        }
        catch (Exception e) {
            String requestId = ContextUtils.getRequestId();
            LogUtil.warn("{} get item attr result error {} {} ", requestId, ContextUtils.getNodeId(),
                    ContextUtils.getGraphId(), e);
            MertricProvider.scopeFunctionError(oneCallerInfo);
        }
        finally {
            MertricProvider.scopeEnd(oneCallerInfo);
        }
        return Maps.newHashMap();
    }

    private ItemServiceRequestProto.ItemServiceResponse doRequest(
            ItemServiceRequestProto.ItemServiceRequest itemServiceRequest) {
        ItemServiceRequestProto.ItemServiceResponse response;
        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(doRequestUmpKey + "." + itemTypeStr), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            response = ((ItemDataService) getService()).getData(itemServiceRequest);
        }
        catch (Exception e) {
            MertricProvider.faultWatcher(watcher);
            if (e instanceof RpcException) {
                if (e.getCause() instanceof ClientTimeoutException) {
                    TrivialLogUtil.warn("调用ItemDataService超时 e:{}, nodeId:{}", ExceptionUtil.stacktraceToString(e),
                            ContextUtils.getNodeId());
                }
            }
            LogUtil.warn("调用ItemDataService失败, {} {} 参数:{}", ContextUtils.getNodeId(), ContextUtils.getGraphId(),
                    Constants.JSONFORMAT.printToString(itemServiceRequest), e);
            return null;
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
        return response;
    }

    protected Map<Long, Map<String, Object>> getItemAttrResult(List<Long> itemIds) {
        ItemServiceRequestProto.ItemServiceRequest itemServiceRequest = newItemServiceRequest(itemIds);
        ItemServiceRequestProto.ItemServiceResponse response = doRequest(itemServiceRequest);
        if (response == null) {
            LogUtil.warn("item data service result empty {}", itemIds);
            return Maps.newHashMap();
        }
        if (CollectionUtils.isEmpty(response.getDataList())) {
            LogUtil.warn("item data service result empty {}, {}", itemIds, response.getMsg());
            return Maps.newHashMap();
        }
        Map<Long, Map<String, Object>> attrResult = new HashMap<>(response.getDataList().size());
        if (itemFeatureListConfig != null) {
            parseLevelTwoFeature(response.getDataList(), attrResult, itemFeatureListConfig);
        }
        return attrResult;
    }

    public Opt16<Map<Long, Map<String, Object>>> responseParse(Opt16<Map<Long, Map<String, Object>>> responseOpt) {
        return responseOpt;
    }

    public void parseLevelTwoFeature(List<ItemServiceRequestProto.ItemRawInfo> dataList,
            Map<Long, Map<String, Object>> valueMap, ItemFeatureListConfig itemFeatureListConfig) {
        if (dataList == null || CollectionUtils.isEmpty(dataList)) {
            return;
        }
        try {
            dataList.forEach(itemRawInfo -> {
                Long itemId = itemRawInfo.getItemId().getInt64Val();
                AbstractMessage itemSecondInfo = Opt16
                    .ofTry(() -> this.itemSecondInfoInvoke(itemFeatureListConfig.getItemType(),
                            itemFeatureListConfig.getLevelOneId(), itemRawInfo.getItemInfo()))
                    .get();
                if (itemSecondInfo == null) {
                    LogUtil.error("Failed to parse first level view, itemType: {}, level one: {}",
                            itemFeatureListConfig.getItemType().name(), itemFeatureListConfig.getLevelOneId());
                    return;
                }
                Map<String, Object> featureMap = valueMap.computeIfAbsent(itemId, (k) -> Maps.newHashMap());
                itemFeatureListConfig.getFeatureList().forEach(feature -> {
                    Descriptors.FieldDescriptor fieldByNumber = itemSecondInfo.getDescriptorForType()
                        .findFieldByNumber(feature.getLevelTwoId());
                    if (fieldByNumber == null
                            || (!fieldByNumber.isRepeated() && !itemSecondInfo.hasField(fieldByNumber))) {
                        LogUtil.info("feature is null : id = {}, feature = {}", itemRawInfo.getItemId().getInt64Val(),
                                feature);
                        return;
                    }
                    Object obj = itemSecondInfo.getField(fieldByNumber);
                    if (obj == null) {
                        LogUtil.warn("get id:{} field:{} value null", itemId, feature.getLevelTwoId());
                        return;
                    }
                    if (obj instanceof List) {
                        if (feature.getFieldMaxNum() > 0) {
                            featureMap.put(feature.getFeatureName(),
                                    ((List<?>) obj).stream()
                                        .limit(feature.getFieldMaxNum())
                                        .collect(Collectors.toList()));
                        }
                        else {
                            featureMap.put(feature.getFeatureName(), obj);
                        }
                    }
                    else {
                        featureMap.put(feature.getFeatureName(), obj);
                    }
                });
            });
        }
        catch (Exception e) {
            LogUtil.error("{} parse level two feature error", ContextUtils.getNodeId(), e);
        }
    }

    private AbstractMessage itemSecondInfoInvoke(ItemServiceRequestProto.ItemType itemType, Integer levelOne,
            ItemInfoProto.ItemInfo itemInfo) throws InvalidProtocolBufferException {
        if (Objects.equals(ItemServiceRequestProto.ItemType.SKU, itemType)) {
            switch (levelOne) {
                case 1:
                    return itemInfo.getSkuInfo().getSkuBaseInfo();
                case 2:
                    return itemInfo.getSkuInfo().getSkuMiningInfo();
                case 106:
                    return itemInfo.getSkuInfo().getContentRecSkuFeatureInfo();
                case 108:
                    return HuangLiuDaShouSkuFeatureInfoProto.HuangLiuDaShouSkuFeatureInfo
                        .parseFrom(itemInfo.getSkuInfo().getHldsSkuFeatureInfo());
                case 130:
                    return MarketChannelSkuFeatureInfoProto.MarketChannelSkuFeatureInfo
                        .parseFrom(itemInfo.getSkuInfo().getMarketChannelSkuFeatureInfo());
                default:
                    return null;
            }

        }
        else if (Objects.equals(ItemServiceRequestProto.ItemType.NAVI_WIDGET, itemType)) {
            return itemInfo.getContentWidgetInfo().getContentRecWidgetFeatureInfo();
        }
        else if (Objects.equals(ItemServiceRequestProto.ItemType.LIVE, itemType)) {
            return itemInfo.getLiveInfo().getContentRecLiveFeatureInfo();
        }
        else if (Objects.equals(ItemServiceRequestProto.ItemType.CREATOR, itemType)) {
            return itemInfo.getCreatorInfo().getContentRecCreatorFeatureInfo();
        }
        else if (Objects.equals(ItemServiceRequestProto.ItemType.TALENT, itemType)) {
            return itemInfo.getTalentInfo().getContentRecTalentFeatureInfo();
        }
        else if (Objects.equals(ItemServiceRequestProto.ItemType.VIDEO, itemType)) {
            return itemInfo.getVideoInfo().getContentRecVideoFeatureInfo();
        }
        else if (Objects.equals(ItemServiceRequestProto.ItemType.ANCHOR, itemType)) {
            return itemInfo.getAnchorInfo().getContentRecAnchorFeatureInfo();
        }
        else if (Objects.equals(ItemServiceRequestProto.ItemType.PROMOTION, itemType)) {
            return itemInfo.getPromotionInfo().getPromotionBaseInfo();
        }
        else if (Objects.equals(ItemServiceRequestProto.ItemType.SPU_INFO, itemType)) {
            return itemInfo.getSpuInfo().getSpuPromotionBaseInfo();
        }
        else if (Objects.equals(ItemServiceRequestProto.ItemType.BRAND, itemType)) {
            return itemInfo.getBrandInfo().getBrandBaseInfo();
        }
        else {
            return null;
        }
    }

}
