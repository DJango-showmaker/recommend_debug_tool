package com.jd.gie.content.recall.basic.operator.third;

import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.model.data.CommonUADSTriggerConfig;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.jsf.gd.error.ClientTimeoutException;
import com.jd.jsf.gd.error.RpcException;
import com.jd.jsf.gd.util.RpcContext;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import com.jd.uads.cli.UadsClient;
import com.jd.uads.cli.action.KeyFieldResponse;
import com.jd.uads.cli.model.UadsRequest;
import com.jd.uads.cli.model.UadsResponse;
import com.jd.uads.codec.proto.SdkServiceRequestProto;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

@Data
@Slf4j
public class CommonUADSTriggerV2Invoker
        extends AbstractUserFeatureInvoker<UadsRequest, Map<String, Object>, Map<String, Object>> {

    private static final String commonUADSTriggerRequestUmpKey = "recall.basic.common.uads.trigger.v2.request";

    private static final String cacheHitUmpKey = "recall.basic.common.uads.trigger.v2.cache.hit";

    private CommonRecallConfig recallConfig;

    protected int defaultTimeout = 40;

    private String pin;

    public CommonUADSTriggerV2Invoker() {
        super();
    }

    public CommonUADSTriggerV2Invoker(String source) {
        super(source);
    }

    public CommonUADSTriggerV2Invoker(String source, String pin) {
        super(source);
        this.pin = pin;
    }

    @Override
    public UadsRequest requestParse() {
        CommonUADSTriggerConfig triggerConfig = recallConfig.getUadsTriggerConfig();
        if (triggerConfig.getFeatureIdMapping() == null) {
            return null;
        }
        if (pin == null || pin.isEmpty()) {
            LogUtil.warn("empty pin, return");
            return null;
        }
        return UadsRequest.builder()
            .keyList(Lists.newArrayList(pin))
            .fieldIdList(new ArrayList<>(triggerConfig.getFeatureIdMapping().keySet()))
            .forceBot(RpcContext.isForceBot())
            .expFlag(triggerConfig.getExpFlag())
            .build();
    }

    @Override
    public Opt16<Map<String, Object>> invoke(UadsRequest request) {
        if (request == null) {
            LogUtil.warn("request is null, return empty");
            return Opt16.ofNullable(Collections.emptyMap());
        }
        return Opt16.ofNullable(getData(request));
    }

    public Map<String, Object> getData(UadsRequest request) {
        return getUADSTriggerResult(request);
    }

    protected Map<String, Object> getUADSTriggerResult(UadsRequest request) {
        try {
            if (recallConfig.getCache()) {
                CommonCacheWrapper<String, Map<String, Object>> cache = CommonCacheFactory.getInstance()
                    .getCache(recallConfig.getCacheConfig());
                if (null == cache) {
                    return getTriggerResult(request);
                }
                else {
                    List<String> keys = Collections.singletonList(getPin());
                    List<String> noCacheKeysWrapper = new ArrayList<>();
                    MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                            RecallMonitorUtils.getEnvUmpKey(cacheHitUmpKey), ContextUtils.getGraphId(),
                            MetricTag.of("nodeId", ContextUtils.getNodeId()));
                    Map<String, Map<String, Object>> valueMap = cache.getAll(keys, noKeys -> {
                        List<String> currentNoCacheKeys = Lists.newArrayList(noKeys);
                        if (TraceUtils.isTraceDebug()) {
                            noCacheKeysWrapper.addAll(currentNoCacheKeys);
                        }
                        Map<String, Object> result = getTriggerResult(request);
                        return noKeys.stream().collect(Collectors.toMap(x -> x, x -> result));
                    });
                    if (noCacheKeysWrapper.isEmpty()) {
                        LogUtil.info("get uads trigger cached");
                    }
                    else {
                        LogUtil.info("get uads trigger requested");
                        MertricProvider.faultWatcher(watcher);
                    }
                    MertricProvider.closeWatcher(watcher);
                    return valueMap.get(getPin());
                }
            }
            else {
                return getTriggerResult(request);
            }
        }
        catch (Exception e) {
            String requestId = ContextUtils.getRequestId();
            LogUtil.error("{} get uads trigger result error {}", requestId, ContextUtils.getNodeId(), e);
        }
        return Maps.newHashMap();
    }

    private UadsResponse doRequest(UadsRequest request) {
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(commonUADSTriggerRequestUmpKey), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            UadsClient userClient = (UadsClient) (getService());
            int timeout = Opt16.ofNullable(recallConfig.getTimeout()).orElse(defaultTimeout);
            return userClient.getOnlineData(request).get(timeout, TimeUnit.MILLISECONDS);
        }
        catch (Exception e) {
            MertricProvider.faultWatcher(watcher);
            if (e instanceof RpcException) {
                if (e.getCause() instanceof ClientTimeoutException) {
                    LogUtil.warn("调用UserDataService超时 processorId:{}", ContextUtils.getNodeId(), e);
                }
                else {
                    LogUtil.warn("调用UserDataService失败", e);
                }
            }
            else if (e instanceof TimeoutException) {
                LogUtil.warn("调用UserDataService超时 processorId:{}", ContextUtils.getNodeId(), e);
            }
            else {
                LogUtil.warn("调用UserDataService失败", e);
            }
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
        return null;
    }

    private Map<String, Object> getTriggerResult(UadsRequest request) {
        UadsResponse response = doRequest(request);
        if (response == null) {
            return Maps.newHashMap();
        }
        Map<String, Object> triggerResult = Maps.newHashMap();
        CommonUADSTriggerConfig triggerConfig = recallConfig.getUadsTriggerConfig();
        KeyFieldResponse keyFieldResponse = response.getData();

        String key = pin;
        for (Map.Entry<Long, String> field : triggerConfig.getFeatureIdMapping().entrySet()) {
            Object tempVal = keyFieldResponse.getValue(key, field.getKey());
            if (tempVal != null) {
                triggerResult.put(field.getValue(), tempVal);
            }
            SdkServiceRequestProto.StatusCode statusCode = keyFieldResponse.getStatus(pin, field.getKey());
            if (statusCode != SdkServiceRequestProto.StatusCode.REQUEST_OK) {
                LogUtil.warn("get field={} {} feature error:{}", field.getKey(), field.getValue(), statusCode.name());
            }
        }
        return triggerResult;
    }

    public Opt16<Map<String, Object>> responseParse(Opt16<Map<String, Object>> responseOpt) {
        return responseOpt;
    }

}