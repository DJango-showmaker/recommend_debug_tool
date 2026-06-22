package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.gie.content.recall.basic.constants.Constants;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.utils.NetUtils;
import com.jd.gie.framework.common.util.spring.SpringUtils;
import com.jd.jsf.gd.util.RpcContext;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Delayed;
import java.util.concurrent.TimeUnit;

@Data
@Slf4j
public class PvLogItem implements Delayed {

    private final static int delayTS = 500;

    private Map<String, Object> pvLogs;

    private long startTime;

    public PvLogItem() {
        this.pvLogs = new HashMap<>();
        this.startTime = System.currentTimeMillis() + delayTS;
    }

    private String requestId;

    private String traceId;

    public static PvLogItem startPvLog() {
        String pin = ContextUtils.getUserPin();
        if (SpringUtils.getBean(LogWhiteListUtils.class).needLog(pin) || TraceUtils.isTraceDebug()) {
            // || SpringUtils.getBean(EnvHolder.class).isPre()) {
            PvLogItem item = new PvLogItem();
            item.log(Constants.PIN, pin);
            item.log(Constants.HOST, NetUtils.getLocalIp());
            String clientIp = RpcContext.getContext().getRemoteHostName();
            item.log(Constants.CLIENT_IP, clientIp);
            item.log(Constants.ENV, ContextUtils.get("ENV"));
            item.log(Constants.BIZ_ID, ContextUtils.getGraphId());
            item.log(Constants.REQUEST_ID, ContextUtils.getRequestId());
            item.requestId = ContextUtils.getRequestId();
            item.log(Constants.TRACE_ID, TraceUtils.getTraceId());
            item.traceId = TraceUtils.getTraceId();
            item.log(Constants.IS_DEBUG, TraceUtils.isTraceDebug());
            return item;
        }
        return null;
    }

    public void logAfterMergeResult(List<Object> recallItemTraceList, BasicRecallItem recallItem) {
        List<Object> traceData = new ArrayList<>(8);
        traceData.add(recallItem.recallItemKey());
        String triggerKey = recallItem.jimKey();
        traceData.add(triggerKey);

        String matchName = recallItem.matchName();
        traceData.add(matchName);

        if (CollectionUtils.isNotEmpty(recallItem.matchNameList())) {
            traceData.add(recallItem.matchNameList());
        }
        else {
            traceData.add(Collections.emptyList());
        }
        if (CollectionUtils.isNotEmpty(recallItem.keyList())) {
            traceData.add(recallItem.keyList());
        }
        else {
            traceData.add(Collections.emptyList());
        }
        recallItemTraceList.add(traceData);
    }

    public void logBeforeMergeResult(List<Object> recallItemTraceList, BasicRecallItem recallItem) {
        List<Object> traceData = new ArrayList<>(8);
        traceData.add(recallItem.recallItemKey());
        String triggerKey = recallItem.jimKey();
        traceData.add(triggerKey);

        String matchName = recallItem.matchName();
        traceData.add(matchName);
        recallItemTraceList.add(traceData);
    }

    public void log(String key, Object value) {
        pvLogs.put(key, value);
    }

    public void reportLog() {
        if (pvLogs.containsKey(Constants.TRACE_ID)) {
            MDC.put("PFTID", pvLogs.get(Constants.TRACE_ID).toString());
        }
        LocalDate today = LocalDate.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        pvLogs.put(Constants.DT, today.format(formatter));
        PVLogUtil.info(pvLogs);
    }

    @Override
    public long getDelay(TimeUnit unit) {
        long curTime = System.currentTimeMillis();
        long diff = startTime - curTime;
        return unit.convert(diff, TimeUnit.MILLISECONDS);
    }

    @Override
    public int compareTo(Delayed o) {
        return Long.compare(this.getDelay(TimeUnit.MILLISECONDS), o.getDelay(TimeUnit.MILLISECONDS));
    }

}
