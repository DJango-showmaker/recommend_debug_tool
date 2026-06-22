package com.jd.gie.content.recall.basic.api;

import com.google.common.collect.Maps;
import com.jd.fastjson.JSON;
import com.jd.framework.thread.core.spring.DongThreadPoolTaskExecutorBean;
import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.RecallType;
import com.jd.gie.content.recall.basic.model.data.TraceData;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.gie.framework.common.util.spring.SpringUtils;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.anyflow.Committer;
import com.jd.rec.anyflow.GraphData;
import com.jd.rec.anyflow.GraphProcessor;
import com.jd.rec.content.anyflow.framework.BizDUCCHolder;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import com.jd.ump.profiler.CallerInfo;
import com.jd.ump.profiler.proxy.Profiler;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import one.util.streamex.IntStreamEx;
import org.slf4j.MDC;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Slf4j
public abstract class FlowProcessor extends GraphProcessor {

    private final static String PROCESSOR_CONFIG_INIT = "processor.config.init";

    private final static String outputCountKey = "recall.basic.processor.output.count";

    ProcessContext processContext;

    private TraceData traceData;

    private String abSwitchKey;

    private boolean nodeOpenDefault;

    private boolean internalNodeClose;

    private String matchName;

    @Getter
    private Map<String, Object> originConfig;

    private boolean enableAsyncTimeout;

    private boolean enableProcessorTimeoutAutoAbort;

    @Setter
    @Getter
    private long nodeTimeOut;

    private ExecutorService executor;

    public FlowProcessor() {
        super();
        executor = null;
        try {
            DongThreadPoolTaskExecutorBean executorService = SpringUtils.getBean("ProcessAsyncExecutor");
            if (executorService != null) {
                this.executor = executorService.getThreadPoolExecutor();
            }
        }
        catch (Exception e) {
            LogUtil.warn("processor async executor config failed", e);
        }
    }

    @Override
    public int config(Object originOption, Consumer<Object> option) {
        parseConfig(originOption);
        option.accept(originOption);
        return 0;
    }

    public static Map<String, Object> parseConfig(Object originOption) {
        if (originOption == null) {
            return Maps.newHashMap();
        }
        Map<String, Object> processorConfig = null;
        if (originOption instanceof String) {
            String configKey = (String) originOption;
            BizDUCCHolder duccHolder = BeansHolder.getInstance().getDuccHolder();
            Map<String, Object> duccConfig = duccHolder.getConfig(configKey,
                    (new StringObjectMapTypeReference()).getType());
            if (duccConfig == null) {
                try {
                    processorConfig = JSON.parseObject(configKey).getInnerMap();
                }
                catch (Exception ignored) {
                    LogUtil.debug("not found option config and config is not map");
                }
            }
            else {
                processorConfig = duccConfig;
            }
        }
        else if (originOption instanceof Map) {
            processorConfig = (Map<String, Object>) originOption;
        }
        else {
            throw new RuntimeException(
                    "not support option type " + originOption + " " + originOption.getClass().getSimpleName());
        }
        return processorConfig;
    }

    protected boolean afterInitProcessorConfig(Object config) {
        return true;
    };

    private void initNodeContext() {
        ContextUtils.setNodeId(vertex.getName());
        MDC.put("PIN", ContextUtils.get("PIN"));
        MDC.put("ENV", ContextUtils.get("ENV"));
        traceData = createTraceData();
    }

    protected void preExecute() {
        CallerInfo info = Profiler
            .registerInfo(RecallMonitorUtils.getEnvUmpKey(PROCESSOR_CONFIG_INIT + "." + ContextUtils.getNodeId()));
        try {
            Map<String, Object> processorConfig = parseConfig(vertex.getOption());
            this.originConfig = processorConfig;
            if (processorConfig != null) {
                this.abSwitchKey = (String) processorConfig.getOrDefault(ConstantsConfig.AB_SWITCH_KEY, null);
                String switchDefaultStr = (String) processorConfig.getOrDefault(ConstantsConfig.SWITCH_DEFAULT, null);
                this.nodeOpenDefault = switchDefaultStr == null || "true".equals(switchDefaultStr);
                parseNodeInternalCloseLabel();
                Object config = doInitProcessorConfig(processorConfig, getRecallConfig());
                if (!afterInitProcessorConfig(config)) {
                    throw new RuntimeException(this.getClass().getSimpleName() + " init failed");
                }
                if (config instanceof CommonRecallConfig) {
                    ((CommonRecallConfig) config).setProcessorType(getProcessorType());
                }
            }
            else {
                this.nodeOpenDefault = true;
            }

            if (processContext.getRequest() != null) {
                String debugStr = String.valueOf(RequestUtils.getProcessContextValue(processContext, "debug"));
                String isDebugStr = String.valueOf(RequestUtils.getProcessContextValue(processContext, "isDebug"));
                TraceUtils.putTraceDebug("true".equals(debugStr) || "true".equals(isDebugStr));
            }
        }
        catch (Exception e) {
            Profiler.functionError(info);
            throw e;
        }
        finally {
            Profiler.registerInfoEnd(info);
        }
    }

    protected <T> T getAnonymousInput(Class<T> tClass, int index) {
        T obj = vertex.getAnonymousDependency(index).getTarget().getValue(tClass);
        if (obj == null) {
            LogUtil.info("{} input is null", vertex.getAnonymousDependency(index).toString());
            return null;
        }
        else {
            return obj;
        }
    }

    protected <T> T getNamedIndexInput(Class<T> tClass, int index) {
        T obj = vertex.getNamedDependency(index).getTarget().getValue(tClass);
        if (obj == null) {
            LogUtil.info("{} input is null", vertex.getNamedDependency(index).toString());
            return null;
        }
        else {
            return obj;
        }
    }

    protected <T> T getNamedInput(Class<T> tClass, String name) {
        T obj = vertex.getNamedDependency(name).getTarget().getValue(tClass);
        if (obj == null) {
            LogUtil.info("{} input is null", vertex.getNamedDependency(name).toString());
            return null;
        }
        else {
            return obj;
        }
    }

    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        if (processorConfig != null) {
            enableAsyncTimeout = (boolean) processorConfig.getOrDefault(ConstantsConfig.ENABLE_ASYNC_TIMEOUT, false);
            if (!enableAsyncTimeout) {
                Opt16<RecallProcessorGlobalConfig> configOpt = JsonUtils.getObjectFromGlobal(
                        RecConfigManager.getInstance().getGlobalConfig(), "recallProcessorConfig",
                        RecallProcessorGlobalConfig.class);
                if (configOpt.isPresent()) {
                    enableAsyncTimeout = configOpt.get().isEnableAsyncTimeout();
                }
            }
            enableProcessorTimeoutAutoAbort = (boolean) processorConfig
                .getOrDefault(ConstantsConfig.ENABLE_PROCESSOR_TIMEOUT_AUTO_ABORT, false);
            if (!enableProcessorTimeoutAutoAbort) {
                Opt16<RecallProcessorGlobalConfig> configOpt = JsonUtils.getObjectFromGlobal(
                        RecConfigManager.getInstance().getGlobalConfig(), "recallProcessorConfig",
                        RecallProcessorGlobalConfig.class);
                if (configOpt.isPresent()) {
                    enableProcessorTimeoutAutoAbort = configOpt.get().isEnableProcessorTimeoutAutoAbort();
                }
            }
            this.matchName = (String) processorConfig.getOrDefault(ConstantsConfig.MATCH_NAME, "");
        }
        return processorConfig;
    }

    protected void afterExecute() {
        traceData.endTrace();
        ContextUtils.removeNodeId();
        TraceUtils.cleanTraceDebug();
        MDC.remove("PIN");
        MDC.remove("ENV");
    };

    protected abstract boolean dataSetUp();

    protected abstract ProcessorType getProcessorType();

    protected RecallType getRecallType() {
        return RecallType.UNKNOWN;
    }

    protected abstract int doProcess();

    private boolean processAbSwitch() {
        if (internalNodeClose) {
            LogUtil.info("ducc close node:{}", vertex.getName());
            emitEmpty();
            return false;
        }
        if (!this.nodeOpenDefault) {
            if (abSwitchKey == null) {
                LogUtil.info("processor:{} not open", vertex.getName());
                emitEmpty();
                return false;
            }
            boolean switchVal = ProcessContextUtil.getValueFromProcessContext(processContext, abSwitchKey)
                .map("on"::equals)
                .orElse(false);
            if (!switchVal) {
                LogUtil.info("processor:{} not open", vertex.getName());
                emitEmpty();
                return false;
            }
        }
        return true;
    }

    protected abstract CommonRecallConfig getRecallConfig();

    @Override
    public int process() {
        initNodeContext();
        preExecute();
        addNodeBeginTime();
        if (!processAbSwitch()) {
            addNodeEndTime();
            return 0;
        }

        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(RecallMonitorUtils.PROCESSOR_PROCESS_KEY), processContext.getBizId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()),
                MetricTag.of(ConstantsConfig.RECALL_EXP_ID, RequestUtils.getRequestExpId()));
        MethodExecutionWatcher timeoutWatcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(RecallMonitorUtils.PROCESSOR_TIMEOUT_KEY), processContext.getBizId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()),
                MetricTag.of(ConstantsConfig.RECALL_EXP_ID, RequestUtils.getRequestExpId()));
        int returnCode;
        try {
            if (enableProcessorTimeoutAutoAbort && RequestUtils.isRequestTimeout(processContext)) {
                MethodExecutionWatcher tempWatcher = MertricProvider.getWatcher(
                        RecallMonitorUtils.getEnvUmpKey(RecallMonitorUtils.PROCESSOR_AUTO_ABORT_KEY),
                        processContext.getBizId(), MetricTag.of("nodeId", ContextUtils.getNodeId()),
                        MetricTag.of(ConstantsConfig.RECALL_EXP_ID, RequestUtils.getRequestExpId()));
                MertricProvider.closeWatcher(tempWatcher);
                LogUtil.warn("process auto abort for request already timeout");
                returnCode = 0;
                emitEmpty();
                return returnCode;
            }

            if (enableAsyncTimeout
                    && ((getRecallConfig() != null && getRecallConfig().getTimeout() > 0) || nodeTimeOut > 0)) {
                Callable<Integer> processTask = this::doProcess;
                long timeout = getRecallConfig() != null ? getRecallConfig().getTimeout() : nodeTimeOut;
                TimeUnit timeUnit = TimeUnit.MILLISECONDS;
                Future<Integer> future = executor.submit(processTask);
                try {
                    returnCode = future.get(timeout, timeUnit);
                }
                catch (TimeoutException e) {
                    LogUtil.warn("process timeout after {} {}", timeout, timeUnit.name());
                    future.cancel(true);
                    MertricProvider.faultWatcher(timeoutWatcher);
                    emitEmpty();
                    returnCode = 0;
                }
            }
            else {
                returnCode = doProcess();
            }
        }
        catch (Exception e) {
            LogUtil.error("do process failed", e);
            MertricProvider.faultWatcher(watcher);
            emitEmpty();
            // 忽略异常
            return 0;
        }
        finally {
            addNodeEndTime();
            MertricProvider.closeWatcher(watcher);
            MertricProvider.closeWatcher(timeoutWatcher);
            afterExecute();
        }
        return returnCode;
    }

    private void emitEmpty() {
        if (vertex.getAnonymousEmitSize() > 0) {
            for (int i = 0; i < vertex.getAnonymousEmitSize(); i++) {
                Class<?> targetType = vertex.getAnonymousEmit(i).getDeclaredType();
                emitOutputData(getEmptyEmitValue(targetType), i, targetType, 0);
            }
        }
        else {
            Class<?> targetType = vertex.getNamedEmit(0).getDeclaredType();
            emitOutputData(getEmptyEmitValue(targetType), 0, targetType, 0);
        }
    }

    private Object getEmptyEmitValue(Class<?> targetType) {
        if (targetType == null) {
            return null;
        }
        if (ProcessContext.class.isAssignableFrom(targetType)) {
            return processContext;
        }
        else if (MaterialItems.class.isAssignableFrom(targetType)) {
            return new MaterialItems(Collections.emptyList());
        }
        else if (List.class.isAssignableFrom(targetType)) {
            return Collections.emptyList();
        }
        else if (Set.class.isAssignableFrom(targetType)) {
            return Collections.emptySet();
        }
        else if (Map.class.isAssignableFrom(targetType)) {
            return Collections.emptyMap();
        }
        else {
            throw new RuntimeException(ContextUtils.getNodeId() + " not support type " + targetType.getName());
        }
    }

    private TraceData createTraceData() {
        processContext = vertex.getGraphContext(ProcessContext.class);
        List<TraceData> traceDataList = (List<TraceData>) processContext.getContextData()
            .get(ConstantsConfig.TRACE_LOG_LIST)
            .getValue();
        TraceData tempData = new TraceData();
        tempData.beginTrace();
        tempData.setNodeId(this.getClass().getSimpleName() + " " + vertex.getName());
        if (option() != null) {
            tempData.setOption(option().toString());
        }
        traceDataList.add(tempData);
        TraceUtils.putContextTraceData(tempData);
        return tempData;
    }

    private void addNodeEndTime() {
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("node end " + System.currentTimeMillis());
        }
    }

    private void addNodeBeginTime() {
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("node begin " + System.currentTimeMillis());
        }
    }

    protected <T> int emitOutputData(T obj, int index, Class<?> targetType, int outputCount) {
        GraphData graphData;
        if (vertex.getAnonymousEmitSize() > 0) {
            graphData = vertex.getAnonymousEmit(index);
            LogUtil.info("emit data index={} name={} outputCount={}", index, graphData.getName(), outputCount);
        }
        else {
            graphData = vertex.getNamedEmit(index);
            LogUtil.info("emit data name={} outputCount={}", graphData.getName(), outputCount);
        }
        reportNodeCountPFinder(outputCount);
        if (getProcessorType() == ProcessorType.TRIGGER && this.originConfig != null
                && "true".equals(this.originConfig.getOrDefault("needLogTrigger", ""))) {
            PVLogInfoUtils.logAsync(graphData.getName(), () -> {
                MaterialItems items = (MaterialItems) obj;
                if (items != null && items.data() != null) {
                    return items.data()
                        .stream()
                        .map(t -> Opt16
                            .ofNullable(t.<TriggerItem>getFieldValue(BasicRecallFieldNameEnums.brTriggerItem))
                            .map(TriggerItem::triggerKey)
                            .orElse(""))
                        .collect(Collectors.toList());
                }
                else {
                    return Collections.emptyList();
                }
            });
        }
        try (Committer<?> committer = graphData.output().emit(targetType)) { // 使用targetType
            @SuppressWarnings("unchecked")
            Committer<T> typedCommitter = (Committer<T>) committer;
            if (typedCommitter != null && typedCommitter.isValid()) {
                typedCommitter.setValue(obj);
                if (targetType.isAssignableFrom(MaterialItems.class)) {
                    graphData.setEmpty(outputCount == 0);
                }
            }
            else {
                LogUtil.warn("Invalid committer encountered.");
            }
        }
        catch (Exception e) {
            LogUtil.error("Error occurred while emitting data.", e);
            return -1;
        }
        return 0;
    }

    private void reportNodeCountPFinder(int outputCount) {
        traceData.setOutputCount(outputCount);
        MetricTag[] tags = new MetricTag[] { MetricTag.of("nodeId", ContextUtils.getNodeId()),
                MetricTag.of(ConstantsConfig.RECALL_EXP_ID, RequestUtils.getRequestExpId()) };
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(RecallMonitorUtils.getEnvUmpKey(outputCountKey),
                ContextUtils.getGraphId(), tags);
        if (outputCount == 0) {
            MertricProvider.faultWatcher(watcher);
        }
        if (watcher != null) {
            watcher.closeWithElapsedTime(outputCount, TimeUnit.MILLISECONDS);
        }

        // 记录 RECALL 类型节点的 outputCount 到 BizCounterLog
        if (getProcessorType() == ProcessorType.RECALL) {
            BizCounterLogUtils.logRecallOutputCount(this.matchName, vertex.getName(), outputCount);
        }
    }

    private void parseNodeInternalCloseLabel() {
        internalNodeClose = false;
        try {
            String nodeCloseKey = "global_node_close";
            BizDUCCHolder duccHolder = BeansHolder.getInstance().getDuccHolder();
            Map<String, Object> closeInfo = duccHolder.getConfig(nodeCloseKey,
                    (new StringObjectMapTypeReference()).getType());
            if (closeInfo == null) {
                return;
            }
            if ((Boolean) closeInfo.getOrDefault(vertex.getName(), false)) {
                internalNodeClose = true;
            }
        }
        catch (Exception e) {
            LogUtil.error("parse node close config error", e);
        }
    }

    @Override
    public int setup() {
        declareDependencyEssentialType();
        if (dataSetUp()) {
            return 0;
        }
        else {
            throw new RuntimeException("data setup error");
        }
    }

    protected <T> void declareAllAnonymousEmitType(Class<T> type) {
        if (vertex.getAnonymousEmitSize() > 0) {
            IntStreamEx.range(vertex.getAnonymousEmitSize()).forEach(idx -> {
                vertex.getAnonymousEmit(idx).declareType(type);
            });
        }
    }

    protected void declareDependencyEssentialType() {
        Opt16<RecallProcessorGlobalConfig> configOpt = JsonUtils.getObjectFromGlobal(
                RecConfigManager.getInstance().getGlobalConfig(), "recallProcessorConfig",
                RecallProcessorGlobalConfig.class);
        if (!configOpt.map(RecallProcessorGlobalConfig::isEnableEssential).orElse(false)) {
            return;
        }
        log.info("{} {} processor enable essential", vertex.getName(), getRecallType());
        if (getRecallType() == RecallType.KKV) {
            // kkv 召回依赖trigger, 若trigger为空 kkv节点可跳过，emit null
            declareDependencyType();
        }
        else if (getRecallType() == RecallType.FETCH_ATTR) {
            declareDependencyType();
        }
    }

    private void declareDependencyType() {
        log.info("{} dependency anonymous {} named {}", vertex.getName(), vertex.getAnonymousDependencySize(),
                vertex.getNamedDependencySize());
        if (vertex.getAnonymousDependencySize() == 1 && vertex.getNamedDependencySize() == 0) {
            log.info("set vertex {} dependency {} essential", vertex.getName(),
                    vertex.getAnonymousDependency(0).getTarget().getName());
            vertex.getAnonymousDependency(0).declareEssential(true);
        }
        else if (vertex.getAnonymousDependencySize() == 0 && vertex.getNamedDependencySize() == 1) {
            log.info("set vertex {} dependency {} essential", vertex.getName(),
                    vertex.getNamedDependency(0).getTarget().getName());
            vertex.getNamedDependency(0).declareEssential(true);
        }
    }

}
