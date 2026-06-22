package com.jd.gie.content.recall.basic.operator.utils;

import com.google.common.collect.Maps;
import com.jd.pfinder.profiler.sdk.PfinderContext;
import com.jd.pfinder.profiler.sdk.metric.Histogram;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricPlan;
import lombok.AllArgsConstructor;

import java.util.LinkedHashMap;
import java.util.Map;

public class MonitorHelper {

    private static final ThreadLocal<Map<String, MetricPlan<Histogram>>> pfinderHistogramMap = ThreadLocal
        .withInitial(Maps::newHashMap);

    @AllArgsConstructor
    public enum MonitorNameEnum {

        OP_PRIFIX("processor"), GRAPH_RUNNER("graph.runner"), P_SERVICE("pservice"),
        MQ_MESSAGE_LANTENCY("mq.message.lantency"),
        /**
         * HTTP调用状态监控 tags: path, httpStatusCode, bizStatusCode
         */
        HTTP_CALL_STATUS("http.call.status"),;

        public final String name;

    };

    public static MethodExecutionWatcher getHistogramWatcher(String monitorName,
            LinkedHashMap<String, String> tagName2Value) {
        Map<String, MetricPlan<Histogram>> histogramMap = pfinderHistogramMap.get();
        if (!histogramMap.containsKey(monitorName)) {
            histogramMap.put(monitorName,
                    PfinderContext.getMetricRegistry()
                        .histogram(monitorName)
                        .tagKeys(tagName2Value.keySet().toArray(new String[0]))
                        .build());
        }
        MetricPlan<Histogram> pfinderMHistogram = histogramMap.get(monitorName);
        return pfinderMHistogram.ofTagValues(tagName2Value.values().toArray(new String[0])).watcher();
    }

}
