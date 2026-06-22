package com.jd.gie.content.recall.basic.operator.processor.merge.generic.util;

import com.jd.gie.content.recall.basic.operator.utils.PfinderReportHelper;
import com.jd.gie.content.recall.basic.operator.utils.RecallMonitorUtils;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 合并策略错误上报工具类
 *
 * @author recall-basic-engine
 */
public class MergeStrategyErrorReporter {

    /**
     * 上报字段缺失错误 动态采样逻辑:预发环境采样率1(全量),生产环境采样率1000
     * @param fieldName 缺失的字段名
     */
    public static void reportMissingField(String fieldName) {
        String errorKey = "merge_strategy_field_missing_error";
        Map<String, String> tags = new HashMap<>();
        tags.put("field", fieldName);
        PfinderReportHelper.reportCount(errorKey, tags, 1);

        // 动态采样逻辑:预发环境采样率1(全量),生产环境采样率1000
        // long rate = 1000;
        // try {
        // if (BeansHolder.getInstance() != null &&
        // BeansHolder.getInstance().getEnvHolder() != null) {
        // if (BeansHolder.getInstance().getEnvHolder().isPre()) {
        // rate = 1;
        // }
        // }
        // } catch (Exception e) {
        // // ignore, use default rate
        // }
        // rate = 1;
        // if (ERROR_COUNTER.incrementAndGet() % rate == 0) {
        // UMP Monitor

        // MetricTag[] tags = { MetricTag.of("nodeId", ContextUtils.getNodeId()),
        // MetricTag.of("field", fieldName) };
        // MethodExecutionWatcher watcher =
        // MertricProvider.getWatcher(RecallMonitorUtils.getEnvUmpKey(errorKey),
        // ContextUtils.getGraphId(), tags);
        // if (watcher != null) {
        // MertricProvider.faultWatcher(watcher);
        // watcher.closeWithElapsedTime(0, TimeUnit.MILLISECONDS);
        // }
        // }
    }

    /**
     * 上报字段统计信息
     * @param strategyType 策略类型 (dedup/sort/filter/quota)
     * @param fieldName 字段名
     * @param existsCount 存在该字段的item数量
     * @param missingCount 缺失该字段的item数量
     */
    public static void reportFieldStatistics(String strategyType, String fieldName, int existsCount, int missingCount) {
        try {
            String statsKey = "merge_strategy_field_statistics";
            int total = existsCount + missingCount;
            if (total == 0) {
                return;
            }
            // 计算可用率: (total - missingCount) / total * 1000
            double ratio = 1.0 * existsCount / total * 1000;

            MetricTag[] tags = { MetricTag.of("nodeId", ContextUtils.getNodeId()),
                    MetricTag.of("strategy", strategyType), MetricTag.of("field", fieldName) };
            MethodExecutionWatcher watcher = MertricProvider.getWatcher(RecallMonitorUtils.getEnvUmpKey(statsKey),
                    ContextUtils.getGraphId(), tags);
            if (watcher != null) {
                watcher.closeWithElapsedTime((long) ratio, TimeUnit.MILLISECONDS);
            }
        }
        catch (Exception e) {
            // ignore reporting errors
        }
    }

}
