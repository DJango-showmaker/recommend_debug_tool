package com.jd.gie.content.recall.basic.operator.third;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.model.data.SingleFeatureConfig;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.framework.common.mertrics.MertricHolder;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.jsf.gd.error.ClientTimeoutException;
import com.jd.jsf.gd.error.RpcException;
import com.jd.jsf.gd.util.RpcContext;
import com.jd.ninen.repo.jimdbDataTool.util.CompletableFutureExpandUtils;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import com.jd.uads.cli.UadsClient;
import com.jd.uads.cli.action.KeyFieldResponse;
import com.jd.uads.cli.model.UadsRequest;
import com.jd.uads.cli.model.UadsResponse;
import com.jd.uads.codec.proto.SdkServiceRequestProto;
import lombok.Data;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

@Data
@Slf4j
public class CommonUADSItemAttrV2Invoker extends CommonUADSItemAttrInvoker {

    public CommonUADSItemAttrV2Invoker() {
        super();
    }

    public CommonUADSItemAttrV2Invoker(String source) {
        super(source);
    }

    @Override
    public Opt16<Map<Long, Map<String, Object>>> invoke(List<List<Long>> itemIdsList) {
        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        if (!recallConfig.getUadsItemAttrConfig().isUseNewCache()) {
            return super.invoke(itemIdsList);
        }
        MertricHolder newCacheCallerInfo = MertricProvider.registerInfo(
                RecallMonitorUtils.getEnvUmpKey(useNewCacheUmpKey + "." + itemTypeStr), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()), MetricTag.of("isNew", "1"));

        MertricHolder callerInfo = MertricProvider.registerInfo(
                RecallMonitorUtils.getEnvUmpKey(allRequestUmpKey + "." + itemTypeStr), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            return getAllItemAttrResult(itemIdsList);
        }
        catch (Exception e) {
            LogUtil.warn("get all item attr result error", e);
            MertricProvider.scopeFunctionError(callerInfo);
        }
        finally {
            MertricProvider.scopeEnd(callerInfo);
            MertricProvider.scopeEnd(newCacheCallerInfo);
        }
        return Opt16.empty();
    }

    protected Opt16<Map<Long, Map<String, Object>>> getAllItemAttrResult(List<List<Long>> itemIdsList) {
        if (itemFeatureListConfig.getCacheConfig() != null) {
            CommonCacheWrapper<Long, Map<String, Object>> cache = CommonCacheFactory.getInstance()
                .getCache(itemFeatureListConfig.getCacheConfig());
            if (null == cache) {
                return batchGetItemAttrResult(itemIdsList);
            }
            else {
                List<Long> itemIds = itemIdsList.stream().flatMap(Collection::stream).collect(Collectors.toList());
                List<Integer> reqCacheStats = new ArrayList<>();
                reqCacheStats.add(itemIds.size());
                List<Long> noCacheKeysWrapper = new ArrayList<>();
                Map<Long, Map<String, Object>> valueMap = cache.getAll(itemIds, noKeys -> {
                    List<Long> currentNoCacheKeys = Lists.newArrayList(noKeys);
                    noCacheKeysWrapper.addAll(currentNoCacheKeys);
                    List<List<Long>> tempIdsList = new ArrayList<>(CollUtil.split(currentNoCacheKeys,
                            Opt16.ofNullable(recallConfig.getBatchSize()).filter(t -> t > 0).orElse(defaultBatchSize)));
                    LogUtil.debug("{} no cache keys:{} batch {}", itemFeatureListConfig.getItemType().name(),
                            currentNoCacheKeys.size(), tempIdsList.size());
                    return batchGetItemAttrResult(tempIdsList).orElse(Collections.emptyMap());
                });
                reqCacheStats.add(noCacheKeysWrapper.size());
                long size = cache.estimatedSize();
                reqCacheStats.add(Math.toIntExact(size));
                LogUtil.debug("{} cached key count:{}", itemFeatureListConfig.getItemType().name(),
                        itemIds.stream().filter(x -> !noCacheKeysWrapper.contains(x)).count());
                LogUtil.debug("{} query key count:{}", itemFeatureListConfig.getItemType().name(),
                        noCacheKeysWrapper.size());
                String itemTypeStr = itemFeatureListConfig.getItemType().name();
                MonitorUtils.reportCacheHit(reqCacheStats, cacheHitUmpKey + "." + itemTypeStr,
                        cacheSizeUmpKey + "." + itemTypeStr);
                return Opt16.ofNullable(valueMap);
            }
        }
        else {
            return batchGetItemAttrResult(itemIdsList);
        }
    }

    public Opt16<Map<Long, Map<String, Object>>> batchGetItemAttrResult(List<List<Long>> itemIdsList) {
        int timeout = Opt16.ofNullable(recallConfig.getTimeout()).orElse(defaultTimeout);
        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MertricHolder callerInfo = MertricProvider.registerInfo(
                RecallMonitorUtils.getEnvUmpKey(batchRequestUmpKey + "." + itemTypeStr), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        List<CompletableFuture<Map<Long, Map<String, Object>>>> itemAttrRespList = itemIdsList.stream()
            .map(itemIds -> CompletableFuture.supplyAsync(() -> getSourceItemAttrResult(itemIds), executor))
            .map(cf -> CompletableFutureExpandUtils.orTimeout(cf, timeout, TimeUnit.MILLISECONDS))
            .collect(Collectors.toList());
        try {
            CompletableFuture.allOf(itemAttrRespList.toArray(new CompletableFuture[] {}))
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
        }
        return Opt16.ofNullable(itemAttrRespList.stream().map(cf -> {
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

    @Override
    protected Map<Long, Map<String, Object>> getSourceItemAttrResult(List<Long> itemIds) {
        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MertricHolder oneCallerInfo = MertricProvider.registerInfo(
                RecallMonitorUtils.getEnvUmpKey(requestUmpKey + "." + itemTypeStr), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            return getItemAttrResult(itemIds);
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

    @NotNull
    private UadsRequest buildUadsRequest(List<Long> list) {
        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(doRequestItemCountUmpKey + "." + itemTypeStr),
                ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()));
        watcher.closeWithElapsedTime(list.size(), TimeUnit.MILLISECONDS);
        watcher.close();
        return UadsRequest.builder()
            .keyList(list.stream().map(String::valueOf).distinct().collect(Collectors.toList()))
            .fieldIdList(getItemFeatureListConfig().getFeatureList()
                .stream()
                .map(SingleFeatureConfig::getFieldId)
                .distinct()
                .collect(Collectors.toList()))
            .forceBot(RpcContext.isForceBot())
            .expFlag(itemFeatureListConfig.getExpFlag())
            .queryBatchSize(Opt16.ofNullable(recallConfig.getUadsItemAttrConfig().getQueryBatchSize()).orElse(50))
            .enableServerCache(recallConfig.getUadsItemAttrConfig().isEnableServerCache())
            .build();
    }

    @Override
    protected Map<Long, Map<String, Object>> getItemAttrResult(List<Long> itemIds) {
        List<String> keyList = itemIds.stream().map(String::valueOf).collect(Collectors.toList());
        UadsRequest request = buildUadsRequest(itemIds);
        UadsResponse uadsResponse = doRequest(request);
        if (uadsResponse == null) {
            return Collections.emptyMap();
        }
        KeyFieldResponse keyFieldResponse = uadsResponse.getData();
        Map<Long, Map<String, Object>> dataResult = new HashMap<>(itemIds.size());

        List<SingleFeatureConfig> featureList = getItemFeatureListConfig().getFeatureList();
        for (int i = 0; i < keyList.size(); i++) {
            Map<String, Object> fieldMap = new HashMap<>(featureList.size());
            for (SingleFeatureConfig field : featureList) {
                Object tempVal = keyFieldResponse.getValue(keyList.get(i), field.getFieldId());
                if (tempVal != null) {
                    fieldMap.put(field.getFeatureName(), tempVal);
                }
                SdkServiceRequestProto.StatusCode statusCode = keyFieldResponse.getStatus(keyList.get(i),
                        field.getFieldId());
                if (statusCode != SdkServiceRequestProto.StatusCode.REQUEST_OK) {
                    LogUtil.warn("get field={} feature error:{}", field.getFieldId(), statusCode.name());
                }
            }
            dataResult.put(itemIds.get(i), fieldMap);
        }
        return dataResult;
    }

    private UadsResponse doRequest(UadsRequest request) {
        String itemTypeStr = itemFeatureListConfig.getItemType().name();
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(doRequestUmpKey + "." + itemTypeStr), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            UadsClient itemClient = (UadsClient) (getService());
            if (itemClient == null) {
                LogUtil.error("调用ItemDataService失败, itemClient is null");
                return null;
            }
            if (itemClient.getClientContext() == null) {
                LogUtil.error("调用ItemDataService失败, client context is null");
                return null;
            }
            int timeout = Opt16.ofNullable(recallConfig.getTimeout()).orElse(defaultTimeout);
            return itemClient.getOnlineData(request).get(timeout, TimeUnit.MILLISECONDS);
        }
        catch (Exception e) {
            MertricProvider.faultWatcher(watcher);
            if (e instanceof RpcException) {
                if (e.getCause() instanceof ClientTimeoutException) {
                    TrivialLogUtil.warn("调用ItemDataService超时 e:{},processorId:{}", ExceptionUtil.stacktraceToString(e),
                            ContextUtils.getNodeId());
                }
                else {
                    LogUtil.error("调用ItemDataService失败，error={}", ExceptionUtil.stacktraceToString(e));
                }
            }
            else if (e instanceof TimeoutException) {
                TrivialLogUtil.warn("调用ItemDataService超时 e:{},processorId:{}", ExceptionUtil.stacktraceToString(e),
                        ContextUtils.getNodeId());
            }
            else {
                LogUtil.error("调用ItemDataService失败，error={}", ExceptionUtil.stacktraceToString(e));
            }
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
        return null;
    }

}