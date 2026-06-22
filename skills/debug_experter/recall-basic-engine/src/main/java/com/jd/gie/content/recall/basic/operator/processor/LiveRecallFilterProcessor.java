package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.NumberUtil;
import com.github.benmanes.caffeine.cache.Cache;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.common.collect.Sets;
import com.jd.framework.thread.core.spring.DongThreadPoolTaskExecutorBean;
import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.AbstractESInvoker;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.ESInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.LiveSkuFilterESInvoker;
import com.jd.gie.content.recall.basic.model.ESRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.MonitorUtils;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.gie.framework.common.cache.CacheManager;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ThreadUtils;
import com.jd.gie.framework.common.util.spring.SpringUtils;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.rec.anyflow.GraphDependency;
import lombok.Data;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;

@Slf4j
@Data
public class LiveRecallFilterProcessor extends CommonESRecallProcessor {

    private String liveIdFieldName;

    private String skuIdListFieldName;

    private String liveStatusFieldName;

    private boolean filterSwitch;

    private ExecutorService esExecutor;

    private static final String cacheHitUmpKey = "recall.basic.live.skulist.cache.hit";

    private static final String cacheHitRequestUmpKey = "recall.basic.live.skulist.cache.req.hit";

    private static final String cacheSizeUmpKey = "recall.basic.live.skulist.cache.size";

    public LiveRecallFilterProcessor() {
        DongThreadPoolTaskExecutorBean executorService = SpringUtils.getBean("bizESSearchExecutor");
        if (executorService != null) {
            esExecutor = executorService.getThreadPoolExecutor();
        }
        else {
            esExecutor = ThreadUtils.ioExecutorService();
        }
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        liveIdFieldName = (String) processorConfig.get("live_id_field_name");
        skuIdListFieldName = (String) processorConfig.get("sku_id_list_field_name");
        liveStatusFieldName = (String) processorConfig.get("live_status_field_name");
        filterSwitch = "true".equals(processorConfig.getOrDefault("live_sku_filter_switch", "false"));
        return super.doInitProcessorConfig(processorConfig, recallConfig);
    }

    @Override
    protected boolean dataSetUp() {
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            vertex.getAnonymousDependency(i).getTarget().declareType(MaterialItems.class);
        }
        vertex.getAnonymousEmit(0).declareType(Set.class);
        return true;
    }

    @Override
    public int doProcess() {
        if (!filterSwitch) {
            return emitOutputData(Collections.emptySet(), 0, Set.class, 0);
        }
        ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);
        Map<String, Set<String>> liveSkuListMap = new HashMap<>(512);
        Map<String, List<BasicRecallItem>> liveItemListMap = new HashMap<>(512);
        int inputCount = 0;
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            GraphDependency dependency = vertex.getAnonymousDependency(i);
            MaterialItems items = dependency.getTarget().getValue(MaterialItems.class);
            if (items != null && items.data() != null && !items.data().isEmpty()) {
                inputCount += items.data().size();
                items.data().forEach(x -> {
                    BasicRecallItem item = x.getFieldValue(brBasicRecallItem);
                    Set<String> skuSet = liveSkuListMap.computeIfAbsent(item.recallItemId(), o -> new HashSet<>(16));
                    skuSet.add(item.subItemId());
                    List<BasicRecallItem> itemList = liveItemListMap.computeIfAbsent(item.recallItemId(),
                            o -> new ArrayList<>(16));
                    itemList.add(item);
                });
            }
        }
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("total input count:%s", inputCount);
        }
        ESRecallConfig recallConfig = getRecallConfig();
        List<String> liveIds = new ArrayList<>(liveSkuListMap.keySet());
        List<LiveSkuListBean> items = getLiveSkuListWithCache(processContext, recallConfig, liveIds);
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("total live recall count:%s", items.size());
        }
        Set<String> invalidItemKeys = filterInvalidItemKey(liveItemListMap, items);
        return emitOutputData(invalidItemKeys, 0, Set.class, invalidItemKeys.size());
    }

    public List<LiveSkuListBean> getLiveSkuListWithCache(ProcessContext processContext, ESRecallConfig recallConfig,
            List<String> liveIds) {
        try {
            Cache<String, LiveSkuListBean> cache = CacheManager.getInstance().getCache(recallConfig.getCacheConfig());
            if (null == cache) {
                return getLiveSkuList(processContext, recallConfig, liveIds);
            }
            else {
                List<Integer> reqCacheStats = new ArrayList<>();
                reqCacheStats.add(liveIds.size());
                List<String> noCacheKeysWrapper = new ArrayList<>();
                Map<String, LiveSkuListBean> valueMap = cache.getAll(liveIds, nokeys -> {
                    List<String> currentNoCacheKeys = Lists.newArrayList(nokeys);
                    if (TraceUtils.isTraceDebug()) {
                        noCacheKeysWrapper.addAll(currentNoCacheKeys);
                    }
                    List<LiveSkuListBean> results = getLiveSkuList(processContext, recallConfig, currentNoCacheKeys);
                    reqCacheStats.add(nokeys.size());
                    Map<String, LiveSkuListBean> resultMap = Opt16.ofNullable(results)
                        .map(x -> x.stream()
                            .filter(Objects::nonNull)
                            .collect(Collectors.toMap(LiveSkuListBean::liveId, t -> t)))
                        .orElse(Maps.newHashMap());
                    if (TraceUtils.isTraceDebug()) {
                        TraceUtils.addTraceLog("do get cache result, miss:%s ret:%s", currentNoCacheKeys.size(),
                                resultMap.size());
                    }
                    return resultMap;
                });
                if (TraceUtils.isTraceDebug()) {
                    TraceUtils.addTraceLog("cache hit count:%s",
                            (int) liveIds.stream().filter(x -> !noCacheKeysWrapper.contains(x)).count());
                    TraceUtils.addTraceLog("cache miss count:%s", noCacheKeysWrapper.size());
                }
                MonitorUtils.reportCacheHit(reqCacheStats, cacheHitUmpKey, cacheSizeUmpKey);
                // value与key顺序保持一致
                return new ArrayList<>(valueMap.values());
            }
        }
        catch (Exception e) {
            LogUtil.error("get live sku list error", e);
        }
        return Lists.newArrayList();
    }

    private List<LiveSkuListBean> getLiveSkuList(ProcessContext processContext, ESRecallConfig recallConfig,
            List<String> liveIds) {
        try {
            int batchSize = 200;
            int totalChunks = (int) Math.ceil(liveIds.size() / (double) batchSize);
            List<CompletableFuture<List<ESRecallItem>>> futures = new ArrayList<>();
            for (int i = 0; i < totalChunks; i++) {
                int start = i * batchSize;
                int end = Math.min(start + batchSize, liveIds.size());
                List<String> chunkedLiveIds = liveIds.subList(start, end);
                futures.add(toCompletableFuture(
                        esExecutor.submit(() -> doGetLiveSkuList(processContext, chunkedLiveIds, recallConfig))));
            }
            CompletableFuture<Void> allFutures = CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));
            CompletableFuture<List<ESRecallItem>> allItemsFuture = allFutures
                .thenApply(v -> futures.stream().flatMap(future -> {
                    try {
                        return future.join().stream();
                    }
                    catch (Exception e) {
                        LogUtil.error("do get live sku list error", e);
                        return Stream.empty();
                    }
                }).collect(Collectors.toList()));
            List<ESRecallItem> items = allItemsFuture.completeOnTimeout(new ArrayList<>(), 50, TimeUnit.MILLISECONDS)
                .join();
            return convertLiveSkuListBean(items);
        }
        catch (Exception e) {
            LogUtil.error("get live sku error", e);
        }
        return Collections.emptyList();
    }

    private <T> CompletableFuture<T> toCompletableFuture(Future<T> future) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return future.get();
            }
            catch (InterruptedException | ExecutionException e) {
                throw new RuntimeException(e);
            }
        });
    }

    private List<ESRecallItem> doGetLiveSkuList(ProcessContext processContext, List<String> liveIds,
            ESRecallConfig recallConfig) {
        AbstractESInvoker invoker = createESInvoker();
        invoker.setType(recallConfig.getType());
        ESInvokeParam invokeParam = buildInvokerParam(processContext);
        invokeParam.setContextFilterData(liveIds);
        invokeParam.setBizFilterFunc(this::buildLiveSkuFilters);
        invoker.setInvokeParam(invokeParam);
        List<ESRecallItem> items = invoker.doInvoke().orElse(Collections.emptyList());
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("%s recall count:%s", liveIds.size(), items.size());
        }
        return items;
    }

    private List<LiveSkuListBean> convertLiveSkuListBean(List<ESRecallItem> items) {
        return Opt16.ofNullable(items).map(lst -> lst.stream().map(o -> {
            LiveSkuListBean bean = new LiveSkuListBean();
            bean.liveId(o.itemKey());
            List<?> skuList = o.extMultiValueData().get(skuIdListFieldName);
            if (skuList != null) {
                bean.skuList(skuList.stream().map(Object::toString).collect(Collectors.toSet()));
            }
            else {
                bean.skuList(Sets.newHashSet());
            }
            bean.liveStatus(Opt16.ofNullable(o.extData()).map(t -> {
                Object val = t.get(liveStatusFieldName);
                if (val instanceof Integer) {
                    return (Integer) val;
                }
                else {
                    return NumberUtil.parseInt(String.valueOf(val), -1);
                }
            }).orElse(-1));
            return bean;
        }).collect(Collectors.toList())).orElse(Lists.newArrayList());
    }

    private Set<String> filterInvalidItemKey(Map<String, List<BasicRecallItem>> liveItemListMap,
            List<LiveSkuListBean> items) {
        Map<String, Set<String>> liveSkuMap = items.stream()
            .collect(Collectors.toMap(LiveSkuListBean::liveId, LiveSkuListBean::skuList));
        Set<Pair<String, String>> invalidSets = liveItemListMap.entrySet().stream().flatMap(o -> {
            String liveId = o.getKey();
            Set<String> skuSets = liveSkuMap.get(liveId);
            if (CollectionUtils.isNotEmpty(skuSets)) {
                return o.getValue()
                    .stream()
                    .filter(x -> !skuSets.contains(x.subItemId()))
                    .map(x -> Pair.of(x.recallItemKey(), x.matchName()));
            }
            else {
                return Stream.empty();
            }
        }).collect(Collectors.toSet());
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("invalid item key count:%s", invalidSets.size());
            TraceUtils.addTraceLog("invalid item:%s",
                    invalidSets.stream().map(x -> x.getKey() + ":" + x.getValue()).collect(Collectors.toList()));
        }
        LogUtil.error("invalid item:{}",
                invalidSets.stream().map(x -> x.getKey() + ":" + x.getValue()).collect(Collectors.toList()));
        return invalidSets.stream().map(Pair::getKey).collect(Collectors.toSet());
    }

    private void buildLiveSkuFilters(BoolQueryBuilder queryBuilder, ESInvokeParam invokeParam) {
        List<String> liveIds = (List<String>) invokeParam.getContextFilterData();
        BoolQueryBuilder tempQuery = new BoolQueryBuilder();
        tempQuery.filter(QueryBuilders.termsQuery(liveIdFieldName, liveIds));
        queryBuilder.must(tempQuery);
    }

    @Override
    protected AbstractESInvoker createESInvoker() {
        return new LiveSkuFilterESInvoker(getRecallConfig().getDataSource());
    }

    @Accessors(fluent = true)
    @Data
    public static class LiveSkuListBean {

        private String liveId;

        private Set<String> skuList;

        private int liveStatus;

    }

}
