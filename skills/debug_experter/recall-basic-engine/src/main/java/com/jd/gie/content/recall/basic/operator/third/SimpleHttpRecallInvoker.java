package com.jd.gie.content.recall.basic.operator.third;

import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
public abstract class SimpleHttpRecallInvoker extends AbstractSimpleDocRecallInvoker {

    protected static final String requestUmpKey = "recall.basic.http.request";

    protected static final String cacheHitUmpKey = "recall.basic.http.cache.hit";

    protected static final String cacheSizeUmpKey = "recall.basic.http.cache.size";

    public SimpleHttpRecallInvoker() {
    }

    public SimpleHttpRecallInvoker(String dataSource, BasicRecallInvokeParam invokeParam) {
        super(dataSource, invokeParam);
        this.basicInvokeParam = invokeParam;
    }

    private String generateMapCacheKey(Map<String, Object> keyVals) {
        return null;
    }

    @Override
    protected MatchDocs<SimpleDoc> getRecallResult(Map<String, Object> params) {
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(RecallMonitorUtils.getEnvUmpKey(requestUmpKey),
                ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            if (basicInvokeParam.cache()) {
                CommonCacheWrapper<String, MatchDocs<SimpleDoc>> cache = CommonCacheFactory.getInstance()
                    .getCache(basicInvokeParam.cacheConfig());
                if (null == cache) {
                    return getHttpRecallResult(params);
                }
                else {
                    String cacheKey = generateMapCacheKey(params);
                    MatchDocs<SimpleDoc> result = cache.getIfPresent(cacheKey);
                    List<Integer> reqCacheStats = new ArrayList<>();
                    reqCacheStats.add(1);
                    if (result == null) {
                        reqCacheStats.add(1);
                        result = getHttpRecallResult(params);
                        if (result != null && result.size() > 0) {
                            cache.put(cacheKey, result);
                        }
                    }
                    reqCacheStats.add(Math.toIntExact(cache.estimatedSize()));
                    MonitorUtils.reportCacheHit(reqCacheStats, cacheHitUmpKey, cacheSizeUmpKey);
                    return result;
                }
            }
            else {
                return getHttpRecallResult(params);
            }
        }
        catch (Exception e) {
            LogUtil.warn("get http result error {}", e);
            MertricProvider.faultWatcher(watcher);
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
        return null;
    }

    @Override
    protected Opt16<MatchDocs<SimpleDoc>> responseProcess(Opt16<MatchDocs<SimpleDoc>> data) {
        return data;
    }

    protected abstract MatchDocs<SimpleDoc> getHttpRecallResult(Map<String, Object> param);

}
