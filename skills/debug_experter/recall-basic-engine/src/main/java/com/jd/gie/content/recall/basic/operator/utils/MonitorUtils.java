package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
public class MonitorUtils {

    public static void reportCacheHit(List<Integer> reqCacheStats, String cacheHitUmpKey, String cacheSizeUmpKey) {
        try {
            int total = reqCacheStats.get(0);
            int hit = total;
            if (reqCacheStats.size() > 1) {
                hit = total - reqCacheStats.get(1);
            }
            if (total > 0) {
                MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                        RecallMonitorUtils.getEnvUmpKey(cacheHitUmpKey), ContextUtils.getGraphId(),
                        MetricTag.of("nodeId", ContextUtils.getNodeId()));
                if (watcher != null) {
                    double ratio = 1.0 * hit / total * 100;
                    watcher.closeWithElapsedTime((long) ratio, TimeUnit.MILLISECONDS);
                }
            }
            if (reqCacheStats.size() > 2) {
                MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                        RecallMonitorUtils.getEnvUmpKey(cacheSizeUmpKey), ContextUtils.getGraphId(),
                        MetricTag.of("nodeId", ContextUtils.getNodeId()));
                if (watcher != null) {
                    watcher.closeWithElapsedTime(reqCacheStats.get(2), TimeUnit.MILLISECONDS);
                }
            }
        }
        catch (Exception e) {
            LogUtil.error("report cache stat error", e);
        }
    }

    public static void reportJimResponseCount(Opt16<MatchDocs<SimpleDoc>> values, String responseCountUmpKey) {
        try {
            int count = values.map(x -> x.getData().size()).orElse(0);
            MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                    RecallMonitorUtils.getEnvUmpKey(responseCountUmpKey), ContextUtils.getGraphId(),
                    MetricTag.of("nodeId", ContextUtils.getNodeId()));
            if (watcher != null) {
                watcher.closeWithElapsedTime(count, TimeUnit.MILLISECONDS);
            }
        }
        catch (Exception e) {
            LogUtil.error("report response count error", e);
        }
    }

    public static void reportCommonCountMonitor(int count, String countUmpKey) {
        try {
            MethodExecutionWatcher watcher = MertricProvider.getWatcher(RecallMonitorUtils.getEnvUmpKey(countUmpKey),
                    ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()));
            if (watcher != null) {
                watcher.closeWithElapsedTime(count, TimeUnit.MILLISECONDS);
            }
        }
        catch (Exception e) {
            LogUtil.error("report common count error", e);
        }
    }

}
