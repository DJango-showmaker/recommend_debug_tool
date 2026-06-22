package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.gie.content.recall.basic.constants.Constants;
import com.jd.gie.content.recall.basic.utils.NetUtils;
import com.jd.gie.framework.common.util.spring.SpringUtils;
import com.jd.jsf.gd.util.RpcContext;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import org.slf4j.MDC;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Delayed;
import java.util.concurrent.TimeUnit;
import java.util.List;

/**
 * 业务计数日志项，用于统计召回流程中的关键指标 1. 记录每个 RECALL 类型的 FlowProcessor 的 outputCount 2. 记录多路合并后各
 * matchName 的剩余个数
 */
@Data
public class BizCounterLogItem implements Delayed {

    private static final int DELAY_TS = 2000;

    /**
     * 基础信息
     */
    private Map<String, Object> baseInfo;

    /**
     * 每个 RECALL 类型节点的 matchName 的 outputCount 主key: matchName subKey:
     * nodeName(vertex.getName()) value: outputCount
     */
    private Map<String, Map<String, Integer>> recallNodeOutputCount;

    /**
     * 多路合并后各 matchName 的剩余个数 key: matchName value: count
     */
    private Map<String, Integer> mergedMatchNameCount;

    private List<List<String>> itemMatchNameLists;

    private Map<String, Map<String, Integer>> matchNameMap;

    /**
     * 延迟上报时间
     */
    private long startTime;

    public BizCounterLogItem() {
        this.baseInfo = new HashMap<>();
        this.recallNodeOutputCount = new ConcurrentHashMap<>();
        this.mergedMatchNameCount = new ConcurrentHashMap<>();
        this.itemMatchNameLists = new ArrayList<>();
        this.matchNameMap = new HashMap<>();
        this.startTime = System.currentTimeMillis() + DELAY_TS;
    }

    public static BizCounterLogItem startBizCounter() {
        String pin = ContextUtils.getUserPin();
        if (SpringUtils.getBean(LogWhiteListUtils.class).needBizCounterLog() || TraceUtils.isTraceDebug()) {
            BizCounterLogItem item = new BizCounterLogItem();
            item.baseInfo.put(Constants.PIN, pin);
            item.baseInfo.put(Constants.HOST, NetUtils.getLocalIp());
            String clientIp = RpcContext.getContext().getRemoteHostName();
            item.baseInfo.put(Constants.CLIENT_IP, clientIp);
            item.baseInfo.put(Constants.ENV, ContextUtils.get("ENV"));
            item.baseInfo.put(Constants.BIZ_ID, ContextUtils.getGraphId());
            item.baseInfo.put(Constants.SCENE, ContextUtils.get(Constants.SCENE));
            item.baseInfo.put(Constants.UUID, ContextUtils.get(Constants.UUID));
            item.baseInfo.put(Constants.REQUEST_ID, ContextUtils.getRequestId());
            item.baseInfo.put(Constants.TRACE_ID, TraceUtils.getTraceId());
            item.baseInfo.put(Constants.IS_DEBUG, TraceUtils.isTraceDebug());
            return item;
        }
        return null;
    }

    /**
     * 记录 RECALL 节点的 outputCount
     */
    public void logRecallOutputCount(String matchName, String nodeName, int outputCount) {
        Map<String, Integer> nodeCountMap = new HashMap<>();
        nodeCountMap.put(nodeName, outputCount);
        if (recallNodeOutputCount.get(matchName) == null) {
            recallNodeOutputCount.put(matchName, nodeCountMap);
        }
        else {
            recallNodeOutputCount.get(matchName).put(nodeName, outputCount);
        }
    }

    /**
     * 记录合并后 matchName 的剩余个数
     */
    public void logMergedMatchNameCount(String matchName, int count) {
        mergedMatchNameCount.put(matchName, count);
    }

    /**
     * 批量记录合并后 matchName 的剩余个数
     */
    public void logMergedMatchNameCount(Map<String, Integer> matchNameCountMap) {
        if (matchNameCountMap != null && !matchNameCountMap.isEmpty()) {
            mergedMatchNameCount.putAll(matchNameCountMap);
        }
    }

    public void logMergedMatchNameList(List<String> itemMatchNameList) {
        if (itemMatchNameList != null && !itemMatchNameList.isEmpty()) {
            itemMatchNameLists.add(itemMatchNameList);
        }
    }

    /**
     * 处理匹配名称列表，统计每个元素的出现次数和唯一出现次数
     */
    public void processMatchNameList() {
        // 初始化matchNameMap
        if (matchNameMap == null) {
            matchNameMap = new HashMap<>();
        }

        if (itemMatchNameLists == null || itemMatchNameLists.isEmpty()) {
            return;
        }

        for (List<String> subList : itemMatchNameLists) {
            if (subList == null || subList.isEmpty()) {
                continue;
            }

            // 检查是否为唯一元素（子List只有一个元素）
            boolean isUnique = subList.size() == 1;

            for (String item : subList) {
                // 获取当前item的统计Map，不存在则创建
                Map<String, Integer> stats = matchNameMap.computeIfAbsent(item, k -> new HashMap<>());

                // 更新total计数（所有出现次数）
                stats.put("total", stats.getOrDefault("total", 0) + 1);

                // 如果是唯一元素，更新unique计数
                if (isUnique) {
                    stats.put("unique", stats.getOrDefault("unique", 0) + 1);
                }
                else {
                    // 保证unique个数为0时，unique字段依旧存在
                    if (!stats.containsKey("unique")) {
                        stats.put("unique", 0);
                    }
                }
            }
        }
    }

    /**
     * 上报日志
     */
    public void reportLog() {
        if (baseInfo.containsKey(Constants.TRACE_ID)) {
            MDC.put("PFTID", baseInfo.get(Constants.TRACE_ID).toString());
        }
        LocalDate today = LocalDate.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        processMatchNameList();
        Map<String, Object> logData = new HashMap<>(baseInfo);
        logData.put(Constants.DT, today.format(formatter));
        logData.put("recallNodeOutputCount", recallNodeOutputCount);
        logData.put("mergedMatchNameCount", mergedMatchNameCount);
        logData.put("MatchNameMap", matchNameMap);

        BizCounterLogUtil.info(logData);
    }

    @Override
    public long getDelay(TimeUnit unit) {
        long diff = startTime - System.currentTimeMillis();
        return unit.convert(diff, TimeUnit.MILLISECONDS);
    }

    @Override
    public int compareTo(Delayed o) {
        return Long.compare(this.getDelay(TimeUnit.MILLISECONDS), o.getDelay(TimeUnit.MILLISECONDS));
    }

}
