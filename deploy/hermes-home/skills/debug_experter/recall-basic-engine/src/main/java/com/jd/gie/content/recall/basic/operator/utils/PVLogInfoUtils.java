package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.framework.thread.core.spring.DongThreadPoolTaskExecutorBean;
import com.jd.gie.framework.common.util.ThreadUtils;
import com.jd.rec.content.anyflow.framework.BizDUCCHolder;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.concurrent.*;
import java.util.function.Supplier;

@Slf4j
@Component
public class PVLogInfoUtils {

    private static final BlockingQueue<PvLogItem> queue = new DelayQueue<>();

    private static final String INTERNAL_PV_LOG_KEY = "_internal_pv_log";

    @Autowired
    @Qualifier("pvLogThreadExecutor")
    private DongThreadPoolTaskExecutorBean pvLogThreadExecutor;

    private static ExecutorService logExecutor;

    private static void putContextPvLogItem(PvLogItem item) {
        ContextUtils.set(INTERNAL_PV_LOG_KEY, item);
    }

    public static PvLogItem getContextPvLogItem() {
        return ContextUtils.get(INTERNAL_PV_LOG_KEY);
    }

    public static void startLog() {
        if (!openPvLog()) {
            return;
        }
        try {
            PvLogItem item = PvLogItem.startPvLog();
            if (item != null && queue.offer(item, 5, TimeUnit.MILLISECONDS)) {
                putContextPvLogItem(item);
            }
        }
        catch (InterruptedException e) {
            log.error("wait to add  pv log item error", e);
        }
        catch (Exception e) {
            log.error("start log error", e);
        }
    }

    public static boolean openPvLog() {
        try {
            BizDUCCHolder duccHolder = BeansHolder.getInstance().getDuccHolder();
            String switchStr = duccHolder.getConfig("content_recall_basic_pv_log_switch", String.class);
            return "true".equals(switchStr);
        }
        catch (Exception e) {
            log.error("read pv log switch error", e);
        }
        return false;
    }

    public static void log(String key, Object value) {
        PvLogItem item = getContextPvLogItem();
        logTargetPvLogItem(key, value, item);
    }

    public static void logTargetPvLogItem(String key, Object value, PvLogItem item) {
        if (item != null) {
            if (value != null && value.getClass().isArray()) {
                Object[] array = (Object[]) value;
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < array.length; i++) {
                    if (i > 0) {
                        sb.append(",");
                    }
                    sb.append(array[i] != null ? array[i].toString() : "null");
                }
                item.log(key, sb.toString());
            }
            else {
                item.log(key, value);
            }
        }
    }

    public static void logAsync(String key, Supplier<Object> func) {
        logExecutor.submit(() -> {
            try {
                PvLogItem item = getContextPvLogItem();
                if (item != null) {
                    item.log(key, func.get());
                }
            }
            catch (Exception e) {
                log.warn("log async error:{}", key, e);
            }
        });
    }

    public static void log(String key, Supplier<Object> func) {
        try {
            PvLogItem item = getContextPvLogItem();
            if (item != null) {
                item.log(key, func.get());
            }
        }
        catch (Exception e) {
            log.warn("log error:{}", key, e);
        }
    }

    @PostConstruct
    private void init() {
        logExecutor = pvLogThreadExecutor.getThreadPoolExecutor();
        startConsume();
    }

    private void startConsume() {
        Thread consumerThread = new Thread(PVLogInfoUtils::consumePvLog, "PvLogConsumer");
        consumerThread.start();
    }

    private static void consumePvLog() {
        while (true) {
            try {
                PvLogItem ele = queue.take();
                logExecutor.submit(ele::reportLog);
            }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Consumer thread interrupted", e);
            }
            catch (Exception e) {
                log.warn("submit pv log consume task error", e);
            }
        }
    }

}
