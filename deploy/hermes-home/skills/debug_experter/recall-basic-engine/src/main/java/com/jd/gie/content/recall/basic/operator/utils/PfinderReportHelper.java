package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.gie.core.model.consts.StringPool;
import com.jd.pfinder.profiler.sdk.PfinderContext;
import com.jd.pfinder.profiler.sdk.metric.Counter;
import com.jd.pfinder.profiler.sdk.metric.MetricPlan;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static com.jd.gie.framework.common.config.RecConfigConstants.GRAPH_ID;
import static com.jd.gie.framework.common.config.RecConfigConstants.NODE_ID;

/**
 * Pfinder 通用上报工具类
 */
@Slf4j
public class PfinderReportHelper {

    private static final ConcurrentHashMap<String, MetricPlan<Counter>> COUNTER_CACHE = new ConcurrentHashMap<>();

    /**
     * 上报数量统计指标 适用于统计数量、计数等场景，如计划数量、任务数量等
     * @param name 监控名称
     * @param tags tag 键值对，key 为 tag 名称，value 为 tag 值
     * @param count 数量值
     */
    public static void reportCount(String name, Map<String, String> tags, long count) {
        String env = ContextUtils.get("ENV");
        if (env == null) {
            env = BeansHolder.getInstance().getEnvHolder().isPre() ? "pre" : "prod";
        }
        tags.put("graphId", ContextUtils.getGraphId());
        tags.put("nodeId", ContextUtils.getNodeId());
        if (name == null || name.isEmpty()) {
            log.warn("PfinderReportHelper: name is null or empty, skip count report");
            return;
        }
        if (tags == null || tags.isEmpty()) {
            log.warn("PfinderReportHelper: tags is null or empty, skip count report");
            return;
        }

        try {
            // 获取或创建 Counter MetricPlan
            MetricPlan<Counter> metricPlan = getOrCreateCounterPlan(env + "_" + name, tags.keySet());

            // 上报数量
            metricPlan.ofTagValues(tags.values().toArray(new String[0])).increment(count);
        }
        catch (Exception e) {
            log.warn("PfinderReportHelper: reportCount failed, name: {}, tags: {}, count: {}", name, tags, count, e);
        }
    }

    /**
     * 获取或创建 Counter MetricPlan
     * @param name 监控名称
     * @param tagKeys tag 键的集合
     * @return MetricPlan
     */
    private static MetricPlan<Counter> getOrCreateCounterPlan(String name, java.util.Set<String> tagKeys) {
        return COUNTER_CACHE.computeIfAbsent(name,
                k -> PfinderContext.getMetricRegistry().counter(k).tagKeys(tagKeys.toArray(new String[0])).build());
    }

}