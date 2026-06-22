package com.jd.gie.content.recall.basic.service.impl;

import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.extra.spring.SpringUtil;
import com.google.common.collect.Maps;
import com.jd.component.common.model.BizIdentity;
import com.jd.component.donglog.log.BizLogger;
import com.jd.component.donglog.log.BizLoggerContext;
import com.jd.component.donglog.log.DongLogger;
import com.jd.framework.thread.core.spring.DongThreadPoolTaskExecutorBean;
import com.jd.gie.api.framework.entity.Result;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.constants.Constants;
import com.jd.gie.content.recall.basic.model.data.TraceData;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.core.model.consts.StringPool;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.core.model.util.StrUtils;
import com.jd.gie.framework.common.config.consts.ConstantsFrame;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.mertrics.MertricHolder;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ResultUtils;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.jsf.gd.util.RpcContext;
import com.jd.laf.binding.annotation.JsonConverter;
import com.jd.laf.config.spring.annotation.LafValue;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.graphengine.core.utils.OperatorContext;
import com.jd.ninen.recall.entity.RecallItem;
import com.jd.ninen.recall.entity.ResponseBase;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.AnyFlowResult;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import com.jd.rec.content.anyflow.framework.ExecuteAnyFlowWrapper;
import io.vavr.Lazy;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.MapUtils;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.*;
import java.util.concurrent.*;

import static com.jd.gie.core.model.consts.StringPool.*;
import static com.jd.gie.framework.common.config.RecConfigConstants.GRAPH_ID;
import static com.jd.gie.framework.common.config.RecConfigConstants.ID_PREFIX;
import static com.jd.gie.framework.common.util.Constants.RESULT_CODE;

@Slf4j
@Component("contentBasicRecallImpl")
public class ContentBasicRecallImpl extends AbstractRecallEngineServiceImpl {

    @Value("${graph.version:1.0.0}")
    private String graphVersion;

    @LafValue("recall.be.service.biz.timeout")
    @JsonConverter(isSupportGeneric = true)
    public Map<String, Integer> bizTimeoutConfig;

    @Resource(name = "bizProcessorExecutor")
    private DongThreadPoolTaskExecutorBean executorService;

    private static final AnyFlowResult<Object> ERROR_RESULT;

    private static final AnyFlowResult<Object> TIMEOUT_RESULT;
    static {
        ERROR_RESULT = new AnyFlowResult<>();
        ERROR_RESULT.code(-1).message("execute graph error");
        TIMEOUT_RESULT = new AnyFlowResult<>();
        TIMEOUT_RESULT.code(-1).message("execute graph timeout");
    }

    public static BizLogger bizLogger = DongLogger.getBizLogger();

    private final Lazy<Opt16<ExecuteAnyFlowWrapper>> executeWrapper = Lazy
        .of(() -> Opt16.ofTry(() -> SpringUtil.getBean(ExecuteAnyFlowWrapper.class), true)
            .ifFail(t -> log.error("{}.class not found in Spring!", ExecuteAnyFlowWrapper.class.getName())));

    @Override
    public ResponseBase<List<RecallItem>> query(String bizId, Map<String, Object> userRequest) {
        Result result = null;
        ResponseBase<List<RecallItem>> response = null;
        long reqBegin = System.currentTimeMillis();
        try {
            userRequest.put("bizId", bizId);
            result = framework(userRequest);
            response = ResultConvertUtils.result2RecallItemResponse(userRequest, result);
            return response;
        }
        catch (Exception e) {
            log.error("query error", e);
            throw e;
        }
        finally {
            String pin = StrUtils.trimToEmpty(userRequest.get(Constants.PIN));
            String requestId = StrUtils.trimToEmpty(userRequest.get(REQUEST_ID));
            BizLoggerContext ctx = BizLoggerContext.builder()
                .userPin(pin)
                .scenesLabel(BeansHolder.getInstance().getEnvHolder().getHostJsfAlias())
                .delay(System.currentTimeMillis() - reqBegin)
                .success(response != null && response.getData() != null)
                .errCode(result == null ? "NULL" : String.valueOf(result.getCode()))
                .bizIdentity(BizIdentity.builder().bizId("recallId", bizId).build())
                .build();
            bizLogger.info(ctx, "requestId={} query end", requestId);
        }
    }

    @Override
    public ResponseBase exeGraph(String bizId, Map<String, Object> userRequest) {
        userRequest.put("bizId", bizId);
        try {
            Result result = framework(userRequest);
            return ResultConvertUtils.result2Response(userRequest, result);
        }
        catch (Exception e) {
            throw new RuntimeException("exeGraph failed", e);
        }
        finally {
            ContextUtils.clear();
        }
    }

    @Override
    public Result framework(Map<String, Object> recommendParam) {
        String UMP_KEY_PREFIX = ConstantsFrame.METRIC_KEY_PREFIX + "basic.recall";
        log.info("{} start", UMP_KEY_PREFIX);
        long requestStartTime = System.currentTimeMillis();

        // Initialize request parameters
        initializeRequestParams(recommendParam);
        initRequestExpContext(recommendParam);
        String bizId = ProcessContext.getBizId(recommendParam);
        String resultNodeName = getResultNodeName(recommendParam);
        String graphInputNode = getGraphInputNode(recommendParam);

        processLogContext(recommendParam, bizId);
        MertricHolder holder = MertricProvider.registerInfo(RecallMonitorUtils.getEnvUmpKey(UMP_KEY_PREFIX),
                MetricTag.of(ConstantsConfig.RECALL_EXP_ID, RequestUtils.getRequestExpId()));
        ProcessContext processContext = ProcessContext.init(recommendParam, Collections.emptyMap());
        initTraceContext(processContext);
        initContextDefaultThreadPool(processContext);
        addRequestContextParams(processContext, Constants.REQUEST_START_TIME, requestStartTime);

        try {
            String graphId = getGraphId(recommendParam, bizId);
            if (graphId == null) {
                MertricProvider.scopeFunctionError(holder);
                log.warn("graph not found: {}", recommendParam.get(BIZ_ID));
                return new Result();
            }

            return executeGraphWithId(graphId, processContext, graphInputNode, resultNodeName);
        }
        catch (Exception e) {
            log.warn("Failed to execute graph, origin bizId {}", bizId, e);
            MertricProvider.scopeFunctionError(holder);
            return ResultUtils.fail(ExceptionUtil.getSimpleMessage(e));
        }
        finally {
            MertricProvider.scopeEnd(holder);
            clearLogContext();
            PVLogInfoUtils.log("request_cost", System.currentTimeMillis() - requestStartTime);
            log.info("{} finish", UMP_KEY_PREFIX);
        }
    }

    private void initializeRequestParams(Map<String, Object> recommendParam) {
        recommendParam.computeIfAbsent(REQUEST_ID, k -> IdUtil.fastUUID());
    }

    private void initRequestExpContext(Map<String, Object> recommendParam) {
        String expIds = (String) recommendParam.get("expids");
        if (expIds == null) {
            Map<String, Object> params = (Map<String, Object>) recommendParam.get("params");
            if (params != null) {
                expIds = (String) params.get("expids");
            }
        }
        String RECALL_EXP_PREFIX = "IEL_HP_R0_";
        String recallExpId = Opt16.ofNullable(expIds)
            .map(t -> Arrays.stream(t.split(","))
                .filter(o -> o.startsWith(RECALL_EXP_PREFIX))
                .map(o -> o.substring(RECALL_EXP_PREFIX.length()))
                .findFirst()
                .orElse(null))
            .orElse(null);
        RequestUtils.setRequestExpId(recallExpId);
    }

    private void addRequestContextParams(ProcessContext context, String key, Object val) {
        context.addContextData(key, val);
    }

    private String getResultNodeName(Map<String, Object> recommendParam) {
        return recommendParam.containsKey("resultNode") ? (String) recommendParam.get("resultNode")
                : "basic_recall_result";
    }

    private String getGraphInputNode(Map<String, Object> recommendParam) {
        return recommendParam.containsKey("inputNode") ? (String) recommendParam.get("inputNode") : "request";
    }

    private String getGraphId(Map<String, Object> recommendParam, String bizId) {
        String graphId = null;
        if (recommendParam.get("graphId") != null && !String.valueOf(recommendParam.get("graphId")).trim().isEmpty()) {
            graphId = String.valueOf(recommendParam.get("graphId"));
        }
        else if (bizId != null && !bizId.trim().isEmpty()) {
            graphId = bizId;
        }
        else {
            String envGraphId = System.getenv("graphId");
            if (envGraphId != null && !envGraphId.trim().isEmpty()) {
                graphId = envGraphId;
            }
        }
        if (graphId != null) {
            graphId = CharSequenceUtil.addPrefixIfNot(graphId, ID_PREFIX);
        }
        return graphId;
    }

    private Result executeGraphWithId(String graphId, ProcessContext processContext, String graphInputNode,
            String resultNodeName) {
        // Get the execute wrapper
        Opt16<ExecuteAnyFlowWrapper> optWrapper = executeWrapper.get();
        if (optWrapper.isEmpty()) {
            log.error("Execute graphId: {} failed, graphEngine is null!", graphId);
            return new Result();
        }

        ExecuteAnyFlowWrapper egw = optWrapper.get();
        MDC.put(GRAPH_ID, graphId);
        if (log.isInfoEnabled()) {
            log.info("Execute graphId: {}", graphId);
        }

        try {
            AnyFlowResult<Object> anyFlowResult = executeGraphTimedWait(egw, processContext, graphId, graphVersion,
                    graphInputNode, resultNodeName);
            return toResult(anyFlowResult, processContext, processContext.getRecommendParam());
        }
        catch (TimeoutException e) {
            throw new RuntimeException("execute graph timeout", e);
        }
    }

    private static void initTraceContext(ProcessContext processContext) {
        List<TraceData> traceDataList = Collections.synchronizedList(new ArrayList<>());
        processContext.addContextData(ConstantsConfig.TRACE_LOG_LIST, traceDataList);
        TraceData tempData = new TraceData();
        tempData.beginTrace();
        tempData.setNodeId("request_global");
        traceDataList.add(tempData);
        ContextUtils.setNodeId("request_global");
        TraceUtils.putTraceDebug(isDebug(processContext.getRecommendParam()));
        TraceUtils.putContextTraceData(tempData);
        RequestUtils.setRequestContext(processContext);
    }

    protected Result toResult(AnyFlowResult<Object> anyFlowResult, ProcessContext processContext,
            Map<String, Object> requestParam) {
        Integer code = anyFlowResult.code() == null ? Integer.valueOf(-1) : anyFlowResult.code();
        MethodExecutionWatcher watcher = MertricProvider.getWatcher("content.basic.recall.code",
                processContext.getBizId(), MetricTag.of(RESULT_CODE, code.toString()));
        MethodExecutionWatcher emptyWatcher = MertricProvider.getWatcher("content.basic.recall.empty",
                processContext.getBizId());
        try {
            if (anyFlowResult.bizResult() != null) {
                Map<String, Object> result = Maps.newHashMap();
                boolean isEmpty = getFlowResult(anyFlowResult, result);
                if (isEmpty) {
                    MertricProvider.faultWatcher(emptyWatcher);
                }
                List<TraceData> traceDataList = (List<TraceData>) processContext.getContextData()
                    .get(ConstantsConfig.TRACE_LOG_LIST)
                    .getValue();
                result.put("traceLogs", traceDataList);
                return ResultUtils.interruptResult(anyFlowResult.code(), anyFlowResult.message(), result);
            }
        }
        catch (Exception e) {
            log.error("build result error", e);
            MertricProvider.faultWatcher(watcher);
            MertricProvider.faultWatcher(emptyWatcher);
        }
        finally {
            MertricProvider.closeWatcher(watcher);
            MertricProvider.closeWatcher(emptyWatcher);
        }
        return ResultUtils.fail(anyFlowResult.code(), anyFlowResult.message());
    }

    private static void processLogContext(Map<String, Object> recommendParam, String bizId) {
        String requestId = StrUtils.trimToEmpty(recommendParam.get(REQUEST_ID));
        String pin = StrUtils.trimToEmpty(recommendParam.get(Constants.PIN));
        MDC.put(REQUEST_ID, requestId);
        MDC.put(BIZ_ID, bizId);
        MDC.put(Constants.PIN, pin);
        ContextUtils.setRequestId(requestId);
        ContextUtils.setGraphId(bizId);
        if (!RpcContext.isForceBot()) {
            String forceBotVal = MapUtils.getString(recommendParam, "forcebot");
            if (ONE.equals(forceBotVal) || StringPool.TWO.equals(forceBotVal)) {
                RpcContext.startForceBot();
            }
        }
    }

    private boolean getFlowResult(AnyFlowResult<Object> anyFlowResult, Map<String, Object> result) {
        Object data = anyFlowResult.bizResult();
        if (data instanceof Collection) {
            List<?> temp = Arrays.asList(((Collection<?>) data).toArray());
            result.put("data", temp);
            return CollectionUtils.isEmpty(temp);
        }
        else if (data instanceof MaterialItems) {
            // 中间debug结果
            result.put("data", ((MaterialItems) data).data());
            return CollectionUtils.isEmpty(((MaterialItems) data).data());
        }
        else {
            result.put("data", Collections.singletonList(data));
            return data == null;
        }
    }

    private static void clearLogContext() {
        MDC.remove(REQUEST_ID);
        MDC.remove(BIZ_ID);
        MDC.remove(Constants.PIN);
        OperatorContext.clear();
        RpcContext.terminateForceBot();
    }

    private void initContextDefaultThreadPool(ProcessContext processContext) {
        processContext.addContextData(ConstantsConfig.BIZ_PROCESSOR_EXECUTOR, executorService.getThreadPoolExecutor());
    }

    private AnyFlowResult<Object> executeGraphTimedWait(ExecuteAnyFlowWrapper egw, ProcessContext processContext,
            String graphId, String graphVersion, String graphInputNode, String resultNodeName) throws TimeoutException {
        int timeOut = getRequestTimeOut(processContext, graphId);
        addRequestContextParams(processContext, Constants.REQUEST_TIMEOUT, timeOut);
        ExecutorService service = executorService.getThreadPoolExecutor();

        CompletableFuture<AnyFlowResult<Object>> future = CompletableFuture
            .supplyAsync(() -> egw.exeFlow(graphId, graphVersion, null, graphInputNode, processContext,
                    ProcessContext.class, resultNodeName, processContext), service);

        try {
            return future.get(timeOut, TimeUnit.MILLISECONDS);
        }
        catch (TimeoutException e) {
            log.warn("execute graph {} timed out {}", graphId, timeOut);
            future.cancel(true);
            throw new TimeoutException(String.format("%s server execute timed out %d", graphId, timeOut));
        }
        catch (InterruptedException e) {
            log.warn("execute graph {} was interrupted", graphId);
            Thread.currentThread().interrupt();
            throw new TimeoutException(graphId + " execute interrupted");
        }
        catch (ExecutionException e) {
            log.warn("execute graph {} error", graphId, e.getCause());
            throw new RuntimeException(graphId + " execute error", e.getCause());
        }
    }

    private int getRequestTimeOut(ProcessContext processContext, String bizId) {
        int defaultTimeOut = getDefaultTimeoutForBiz(bizId);
        Map<String, Object> param = processContext.getRecommendParam();

        int reqTimeOut = getRequestTimeoutFromParams(param);

        if (reqTimeOut == 0) {
            if (isDebug(param)) {
                return 10000;
            }
            else {
                return defaultTimeOut;
            }
        }

        return reqTimeOut;
    }

    private int getDefaultTimeoutForBiz(String bizId) {
        if (bizTimeoutConfig != null && bizTimeoutConfig.containsKey(bizId)) {
            return bizTimeoutConfig.get(bizId);
        }
        else {
            Opt16<RecallProcessorGlobalConfig> configOpt = JsonUtils.getObjectFromGlobal(
                    RecConfigManager.getInstance().getGlobalConfig(), "recallProcessorConfig",
                    RecallProcessorGlobalConfig.class);
            if (configOpt.isPresent()) {
                int timeout = configOpt.get().getGlobalTimeout();
                if (timeout <= 0) {
                    return 1000;
                }
                else {
                    return timeout;
                }
            }
        }
        return 1000;
    }

    private int getRequestTimeoutFromParams(Map<String, Object> param) {
        Object timeOutObj = null;
        try {
            Map<String, Object> params = (Map<String, Object>) param.get("params");
            if (params != null) {
                Map<String, Object> extRecallParam = (Map<String, Object>) params.get("extRecallParam");
                if (extRecallParam != null) {
                    timeOutObj = extRecallParam.get("requestTimeOut");
                    if (timeOutObj != null) {
                        return convertToInteger(timeOutObj);
                    }
                }
            }
        }
        catch (Exception e) {
            log.warn("Error parsing request timeout from params, {}", timeOutObj, e);
        }
        return 0;
    }

    private int convertToInteger(Object timeOutObj) {
        if (timeOutObj instanceof Number) {
            return ((Number) timeOutObj).intValue();
        }
        else {
            try {
                return NumberUtils.parseNumber(timeOutObj.toString(), Integer.class);
            }
            catch (Exception e) {
                log.warn("Could not parse timeout value: {}", timeOutObj, e);
                return 1000;
            }
        }
    }

    private static boolean isDebug(Map<String, Object> param) {
        String debugStr = String.valueOf(param.getOrDefault("debug", ""));
        String isDebugStr = String.valueOf(param.getOrDefault("isDebug", ""));
        return "true".equals(debugStr) || "true".equals(isDebugStr);
    }

}
