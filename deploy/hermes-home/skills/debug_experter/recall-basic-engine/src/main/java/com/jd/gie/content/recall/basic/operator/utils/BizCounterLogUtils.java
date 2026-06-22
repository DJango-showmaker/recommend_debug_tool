package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.gie.framework.common.util.ThreadUtils;
import com.jd.rec.content.anyflow.framework.BizDUCCHolder;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;

import java.util.List;
import java.util.concurrent.*;

/**
 * 业务计数日志工具，用于异步上报召回流程中的关键统计指标
 */
@Slf4j
@Component
public class BizCounterLogUtils {

    private static final BlockingQueue<BizCounterLogItem> queue = new DelayQueue<>();

    private static final String INTERNAL_BIZ_COUNTER_LOG_KEY = "_internal_biz_counter_log";

    static final ExecutorService LOG_EXECUTOR = ThreadUtils.ioExecutorService(1, 2, new ArrayBlockingQueue<>(500),
            "bizCounterLogExecutor");

    private static void putContextBizCounterLogItem(BizCounterLogItem item) {
        ContextUtils.set(INTERNAL_BIZ_COUNTER_LOG_KEY, item);
    }

    public static BizCounterLogItem getContextBizCounterLogItem() {
        return ContextUtils.get(INTERNAL_BIZ_COUNTER_LOG_KEY);
    }

    /**
     * 启动业务计数日志
     */
    public static void startLog() {
        if (!openBizCounterLog()) {
            return;
        }
        try {
            BizCounterLogItem item = BizCounterLogItem.startBizCounter();
            if (item != null && queue.offer(item, 5, TimeUnit.MILLISECONDS)) {
                putContextBizCounterLogItem(item);
            }
        }
        catch (InterruptedException e) {
            log.error("wait to add biz counter log item error", e);
        }
        catch (Exception e) {
            log.error("start biz counter log error", e);
        }
    }

    /**
     * 检查是否开启业务计数日志
     */
    public static boolean openBizCounterLog() {
        try {
            BizDUCCHolder duccHolder = BeansHolder.getInstance().getDuccHolder();
            String switchStr = duccHolder.getConfig("content_recall_basic_biz_counter_log_switch", String.class);
            return "true".equals(switchStr);
        }
        catch (Exception e) {
            log.error("read biz counter log switch error", e);
        }
        return false;
    }

    /**
     * 记录 RECALL 节点的 outputCount
     */
    public static void logRecallOutputCount(String matchName, String nodeName, int outputCount) {
        BizCounterLogItem item = getContextBizCounterLogItem();
        if (item != null) {
            item.logRecallOutputCount(matchName, nodeName, outputCount);
        }
    }

    /**
     * 记录合并后 matchName 的剩余个数
     */
    public static void logMergedMatchNameCount(String matchName, int count) {
        BizCounterLogItem item = getContextBizCounterLogItem();
        if (item != null) {
            item.logMergedMatchNameCount(matchName, count);
        }
    }

    /**
     * 批量记录合并后 matchName 的剩余个数
     */
    public static void logMergedMatchNameCount(java.util.Map<String, Integer> matchNameCountMap) {
        BizCounterLogItem item = getContextBizCounterLogItem();
        if (item != null) {
            item.logMergedMatchNameCount(matchNameCountMap);
        }
    }

    public static void logMergedMatchNameList(List<String> matchNameList) {
        BizCounterLogItem item = getContextBizCounterLogItem();
        if (item != null) {
            item.logMergedMatchNameList(matchNameList);
        }
    }

    @PostConstruct
    private void startConsume() {
        Thread consumerThread = new Thread(BizCounterLogUtils::consumeBizCounterLog, "BizCounterLogConsumer");
        consumerThread.start();
    }

    private static void consumeBizCounterLog() {
        while (true) {
            try {
                BizCounterLogItem ele = queue.take();
                LOG_EXECUTOR.submit(ele::reportLog);
            }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.error("Consumer thread interrupted", e);
            }
            catch (Exception e) {
                log.error("submit biz counter log consume task error", e);
            }
        }
    }

}
