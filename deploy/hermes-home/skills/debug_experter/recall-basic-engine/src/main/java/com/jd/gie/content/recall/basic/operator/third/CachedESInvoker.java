package com.jd.gie.content.recall.basic.operator.third;

import com.github.benmanes.caffeine.cache.Cache;
import com.google.common.hash.Hashing;
import com.google.common.base.Joiner;
import com.google.common.collect.Lists;
import com.jd.gie.content.recall.basic.model.ESDataSourceConfig;
import com.jd.gie.content.recall.basic.model.data.CommonESCacheConfig;
import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.gie.content.recall.basic.operator.utils.ESRepoCacheUtil;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.MonitorUtils;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.gie.framework.common.cache.CacheManager;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.jim.cli.Cluster;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.index.query.*;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.search.fetch.subphase.FetchSourceContext;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

@Data
@Slf4j
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
public abstract class CachedESInvoker extends AbstractESInvoker {

    private static final Joiner LIST_JOINER = Joiner.on(",");

    // 注释
    private Object remoteCacheService;

    protected CachedESInvoker() {
        super();
    }

    protected CachedESInvoker(String esSource) {
        super(esSource);
    }

    protected CachedESInvoker(ESDataSourceConfig esConfig) {
        super(esConfig);
    }

    protected abstract String getCacheHitUmpKey();

    protected abstract String getCacheSizeUmpKey();

    protected abstract String getCacheRequestHitUmpKey();

    protected Opt16<Object> doRequest(SearchRequest request) {
        Opt16<Object> responseOpt = super.invoke(request);
        Opt16<List<ESRecallItem>> parsed = super.responseParse(responseOpt);
        return Opt16.ofNullable(parsed.orElse(Collections.emptyList()));
    }

    @Override
    public Opt16<Object> invoke(SearchRequest request) {
        String currentBizId = invokeParam.getProcessContext().getBizId();
        this.bizId = currentBizId;
        CommonESCacheConfig commonCacheConfig = getInvokeParam().getRecallConfig().getCommonCacheConfig();
        if (Opt16.ofNullable(commonCacheConfig).map(CommonESCacheConfig::getRemote).orElse(false)) {
            String cacheKey = buildCacheKey(request, commonCacheConfig);
            if (cacheKey != null) {
                LogUtil.debug("remote cache key:{}", cacheKey);
                List<ESRecallItem> items = null;
                if (!com.jd.jsf.gd.util.StringUtils.isEmpty(cacheKey)) {
                    items = ESRepoCacheUtil.getRemoteCacheResult((Cluster) remoteCacheService, cacheKey);
                }
                if (CollectionUtils.isEmpty(items)) {
                    LogUtil.debug("remote cache empty");
                    items = doRequest(request).map(x -> (List<ESRecallItem>) x).orElse(Collections.emptyList());
                    ESRepoCacheUtil.storeRemoteCacheResult((Cluster) remoteCacheService, cacheKey, items,
                            commonCacheConfig.getCacheTtl());
                }
                LogUtil.debug("remote cache result count:{}", items.size());
                return Opt16.ofNullable(items);
            }
            return doRequest(request);
        }
        else if (invokeParam.getRecallConfig().getCache()) {
            Cache<String, List<ESRecallItem>> cache = CacheManager.getInstance()
                .getCache(invokeParam.getRecallConfig().getCacheConfig());
            if (null == cache) {
                return doRequest(request);
            }
            String cacheKey = getSearchResultCommonCacheKey(currentBizId, ContextUtils.getNodeId(), request,
                    commonCacheConfig);
            if (cacheKey != null) {
                List<String> keys = Collections.singletonList(cacheKey);
                List<Integer> reqCacheStats = new ArrayList<>();
                reqCacheStats.add(keys.size());
                List<String> noCacheKeysWrapper = new ArrayList<>();
                Map<String, List<ESRecallItem>> valueMap = cache.getAll(keys, nokeys -> {
                    List<String> currentNoCacheKeys = Lists.newArrayList(nokeys);
                    noCacheKeysWrapper.addAll(currentNoCacheKeys);
                    List<ESRecallItem> items = doRequest(request).map(x -> (List<ESRecallItem>) x)
                        .orElse(Collections.emptyList());
                    reqCacheStats.add(nokeys.size());
                    if (CollectionUtils.isEmpty(items)) {
                        return Collections.emptyMap();
                    }
                    return currentNoCacheKeys.stream().collect(Collectors.toMap(x -> x, x -> items));
                });
                TraceUtils.addTraceLog("cached key count:%s",
                        keys.stream().filter(x -> !noCacheKeysWrapper.contains(x)).count());
                TraceUtils.addTraceLog("query key count:%s", noCacheKeysWrapper.size());
                MonitorUtils.reportCacheHit(reqCacheStats, getCacheHitUmpKey(), getCacheSizeUmpKey());
                return Opt16.ofNullable(valueMap.getOrDefault(keys.get(0), Collections.emptyList()));
            }
            return doRequest(request);
        }
        return doRequest(request);
    }

    @Override
    public Opt16<List<ESRecallItem>> responseParse(Opt16<Object> responseOpt) {
        if (!responseOpt.isPresent()) {
            LogUtil.warn("response is empty!");
            return Opt16.ofNullable(Collections.emptyList());
        }
        Object response = responseOpt.get();
        if (response instanceof List) {
            return Opt16.ofNullable((List<ESRecallItem>) response);
        }
        return super.responseParse(responseOpt);
    }

    protected String buildCacheKey(SearchRequest searchRequest, CommonESCacheConfig cacheConfig) {
        if (cacheConfig != null) {
            String cacheKey = getSearchResultCommonCacheKey(bizId, invokeParam.getInvokeNodeId(), searchRequest,
                    cacheConfig);
            if (!com.jd.jsf.gd.util.StringUtils.isEmpty(cacheKey)) {
                LogUtil.debug("remote cache key:{} {}", bizId, cacheKey);
                return cacheKey;
            }
        }
        return null;
    }

    protected String getSearchResultCommonCacheKey(String bizId, String nodeId, SearchRequest searchRequest,
            CommonESCacheConfig commonCacheConfig) {
        String finalDsl = getFinalDsl(searchRequest);
        if (com.jd.jsf.gd.util.StringUtils.isEmpty(finalDsl)) {
            LogUtil.warn("cache key build failed, bizId:{}, nodeId:{}, finalDsl empty, use no cache", bizId, nodeId);
            return null;
        }
        String cacheKey = Hashing.murmur3_128().hashString(finalDsl, StandardCharsets.UTF_8).toString();
        LogUtil.debug("cache key bizId:{} nodeId:{} dsl:{} murmur3:{}", bizId, nodeId, finalDsl, cacheKey);
        return cacheKey;
    }

    private String getFinalDsl(SearchRequest request) {
        if (request == null || request.source() == null) {
            return null;
        }
        return request.source().toString();
    }

}
