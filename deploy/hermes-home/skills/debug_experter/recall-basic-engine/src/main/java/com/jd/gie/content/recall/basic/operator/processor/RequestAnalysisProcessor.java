package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson2.JSON;
import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.constants.Constants;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.core.model.util.StrUtils;
import com.jd.gie.framework.common.config.consts.ConstantsFrame;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.ninen.util.MD5Util;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static com.jd.gie.core.model.consts.StringPool.REQUEST_ID;
import static com.jd.gie.framework.common.util.Constants.MD5_PIN;

@Slf4j
@Data
public class RequestAnalysisProcessor extends FlowProcessor {

    private Map<String, List<String>> multiDimFilterKeys;

    private Boolean transPoolIdParam;

    private String recallABTestParamName;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    public int config(Object originOption, Consumer<Object> option) {
        option.accept(originOption);
        return 0;
    }

    protected boolean dataSetUp() {
        if (vertex.getNamedDependencySize() > 0) {
            vertex.getNamedDependency(0).getTarget().declareType(ProcessContext.class);
        }
        else {
            vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        }
        vertex.getAnonymousEmit(0).declareType(ProcessContext.class);
        return true;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        multiDimFilterKeys = (Map<String, List<String>>) processorConfig
            .getOrDefault(ConstantsConfig.MULTI_DIMENSION_FILTER_KEY, null);

        transPoolIdParam = (Boolean) processorConfig.getOrDefault(ConstantsConfig.TRANS_POOL_ID_PARAM, null);
        recallABTestParamName = (String) processorConfig.get(ConstantsConfig.RECALL_ABTEST_PARAM_NAME);
        return multiDimFilterKeys;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext;
        if (vertex.getNamedDependencySize() > 0) {
            processContext = getNamedIndexInput(ProcessContext.class, 0);
        }
        else {
            processContext = vertex.getAnonymousDependency(0).getTarget().getValue(ProcessContext.class);
        }

        Map<String, Object> recommendParam = Maps.newHashMap(processContext.getRecommendParam());
        LogUtil.debug("{} request param:{}", ContextUtils.getNodeId(), recommendParam);
        processPvLogContext(recommendParam);
        PVLogInfoUtils.log("request_log", processContext.getRecommendParam());
        if (!recommendParam.containsKey("extend") && recommendParam.containsKey("params")) {
            recommendParam.putAll((Map<String, Object>) recommendParam.remove("params"));
        }

        specialProcessParamKey(recommendParam);

        processContext
            .setRequest(ObjectMapperUtils.OBJECT_MAPPER.convertValue(recommendParam, ProcessContext.Request.class)
                .addAllToExt(recommendParam))
            .addContextData(JSON.to(Map.class,
                    processContext.getRequest().getExt().remove(ConstantsFrame.REQUEST_CONTEXT_DATA)));
        parseHistoryContent(processContext);
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("实验参数: " + recommendParam.get("expids"));
            TraceUtils.addTraceLog("Original input parameters: " + recommendParam + ", request： "
                    + JSON.toJSONString(processContext.getRequest()));
        }
        if (processContext.getRequest() != null && StringUtils.isNotEmpty(processContext.getRequest().getPin())) {
            processContext.getRequest().setValue(MD5_PIN, MD5Util.toMD5(processContext.getRequest().getPin()));
        }
        PVLogInfoUtils.log("md5Pin", processContext.getRequest().getExt().get(MD5_PIN));
        parseExpoParam(processContext);
        preProcessPin(processContext);
        processRecallAbTestParam(processContext);
        return emitOutputData(processContext, 0, ProcessContext.class, 1);
    }

    private void specialProcessParamKey(Map<String, Object> recommendParam) {
        Map<String, Object> extend = (Map<String, Object>) recommendParam.get("extend");
        if (extend != null) {
            if (transPoolIdParam == null || transPoolIdParam) {
                Object value = extend.get("pool_id");
                if (value instanceof List) {
                    extend.put("pool_id", ((List<?>) value).get(0));
                }
            }
        }
        Object historyObj = recommendParam.remove("history_content");
        if (extend != null) {
            extend.put("history_content", historyObj);
        }

    }

    private void parseHistoryContent(ProcessContext processContext) {
        ProcessContextUtil.getValueFromProcessContext(processContext, "history_content").ifPresent(x -> {
            List<ProcessContext.Request.HistoryContent> historyObjList = new ArrayList<>();
            if (x instanceof JSONArray) {
                historyObjList = ((JSONArray) x).toJavaList(ProcessContext.Request.HistoryContent.class);
            }
            else if (x instanceof List) {
                historyObjList = JSON.parseArray(JSON.toJSONString(x), ProcessContext.Request.HistoryContent.class);
            }
            processContext.getRequest().setValue("history_content", historyObjList);
        });
    }

    private void preProcessPin(ProcessContext processContext) {
        ProcessContextUtil.getValueFromProcessContext(processContext, "pin").ifPresent(x -> {
            String md5Pin = MD5Util.toMD5((String) x, 32);
            processContext.addContextData("md5Pin", md5Pin);
        });
    }

    private void parseExpoParam(ProcessContext processContext) {
        if (multiDimFilterKeys == null || multiDimFilterKeys.isEmpty()) {
            return;
        }
        Map<String, Map<String, Set<String>>> multiFilterList = multiDimFilterKeys.entrySet()
            .stream()
            .collect(Collectors.toMap(Map.Entry::getKey, e -> {
                Map<String, Set<String>> filterMap = Maps.newHashMap();
                for (String filterKey : e.getValue()) {
                    Opt16<Object> tempValue = RequestUtils.getProcessContextValue(processContext, filterKey);
                    tempValue.ifPresent(obj -> {
                        if (obj instanceof String) {
                            filterMap.put(filterKey, new HashSet<>(StrUtil.split((String) (obj), ",", true, true)));
                        }
                        else if (obj instanceof List) {
                            filterMap.put(filterKey, new HashSet<>((List<String>) obj));
                        }
                        else {
                            LogUtil.error("not support value type:{}", obj.getClass().getSimpleName());
                        }
                    });
                }
                return filterMap;
            }, (v1, v2) -> v1));
        LogUtil.info("request param filter info:{}", multiFilterList);
        PVLogInfoUtils.log("request param filter info", multiFilterList);
        processContext.addContextData(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY, multiFilterList);
    }

    private void processPvLogContext(Map<String, Object> recommendParam) {
        String requestId = StrUtils.trimToEmpty(recommendParam.get(REQUEST_ID));
        String pin = StrUtils.trimToEmpty(recommendParam.get(Constants.PIN));
        Map<String, Object> params = (Map<String, Object>) recommendParam.get("params");
        if (params != null) {
            String scene = String.valueOf(params.getOrDefault("biz_id", ""));
            String uuid = String.valueOf(params.getOrDefault("uuid", ""));
            ContextUtils.set(Constants.SCENE, scene);
            ContextUtils.set(Constants.UUID, uuid);
        }
        ContextUtils.set("PIN", pin);
        ContextUtils.setUserPin(pin);
        ContextUtils.set("ENV", BeansHolder.getInstance().getEnvHolder().isPre() ? "pre" : "prod");
        String bizId = ProcessContext.getBizId(recommendParam);
        ContextUtils.setGraphId(bizId);
        ContextUtils.setRequestId(requestId);
        String debugStr = String.valueOf(recommendParam.getOrDefault("debug", ""));
        String isDebugStr = String.valueOf(recommendParam.getOrDefault("isDebug", ""));
        TraceUtils.putTraceDebug("true".equals(debugStr) || "true".equals(isDebugStr));
        PVLogInfoUtils.startLog();
        BizCounterLogUtils.startLog();
    }

    private void processRecallAbTestParam(ProcessContext processContext) {
        if (StringUtils.isEmpty(recallABTestParamName)) {
            return;
        }
        Opt16<Object> tempValue = RequestUtils.getProcessContextValue(processContext, recallABTestParamName);
        if (!tempValue.isPresent()) {
            return;
        }
        if (tempValue.get() instanceof Map) {
            processContext.getRequest().getExt().putAll((Map<String, Object>) tempValue.get());
        }
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.CONTEXT;
    }

}
