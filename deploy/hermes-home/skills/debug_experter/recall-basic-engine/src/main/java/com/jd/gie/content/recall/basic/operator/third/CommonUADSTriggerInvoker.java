package com.jd.gie.content.recall.basic.operator.third;

import cn.hutool.core.exceptions.ExceptionUtil;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.protobuf.AbstractMessage;
import com.google.protobuf.Descriptors;
import com.jd.datacenter.api.UserDataService;
import com.jd.datacenter.model.proto.user.*;
import com.jd.gie.content.recall.basic.model.data.CommonUADSTriggerConfig;
import com.jd.gie.content.recall.basic.model.data.SingleFeatureConfig;
import com.jd.gie.content.recall.basic.model.data.UserFeatureListConfig;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.core.model.util.Debugger;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.jsf.gd.error.ClientTimeoutException;
import com.jd.jsf.gd.error.RpcException;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.stream.Collectors;

@Data
@Slf4j
public class CommonUADSTriggerInvoker extends
        AbstractUserFeatureInvoker<UserServiceRequestProto.UserServiceRequest, Map<String, Map<String, Object>>, Map<String, Object>> {

    private static final String commonUADSTriggerRequestUmpKey = "recall.basic.common.uads.trigger.request";

    private static final String cacheHitUmpKey = "recall.basic.common.uads.trigger.cache.hit";

    private CommonRecallConfig recallConfig;

    private String pin;

    public CommonUADSTriggerInvoker() {
        super();
    }

    public CommonUADSTriggerInvoker(String source) {
        super(source);
    }

    public CommonUADSTriggerInvoker(String source, String pin) {
        super(source);
        this.pin = pin;
    }

    @Override
    public UserServiceRequestProto.UserServiceRequest requestParse() {
        UserServiceRequestProto.UserServiceRequest.Builder builder = UserServiceRequestProto.UserServiceRequest
            .newBuilder();
        if (StringUtils.isNotEmpty(getToken())) {
            builder.setToken(getToken());
        }
        else {
            builder.setClientId(getClientId()).setPosId(getPosId());
        }
        if (recallConfig == null || recallConfig.getUadsTriggerConfig() == null) {
            throw new RuntimeException("common uads trigger config is null");
        }
        CommonUADSTriggerConfig triggerConfig = recallConfig.getUadsTriggerConfig();
        if (triggerConfig.getUserFeatureList() != null) {
            buildFeatureRequest(builder, triggerConfig.getUserFeatureList());
        }
        if (triggerConfig.getUserBehaviorList() != null) {
            buildFeatureRequest(builder, triggerConfig.getUserBehaviorList());
        }
        if (triggerConfig.getContentRecUserFeatureList() != null) {
            buildFeatureRequest(builder, triggerConfig.getContentRecUserFeatureList());
        }
        if (triggerConfig.getContentRecUserSeqFeatureList() != null) {
            buildFeatureRequest(builder, triggerConfig.getContentRecUserSeqFeatureList());
        }
        if (triggerConfig.getHldsUserBehaviorFeatureList() != null) {
            buildFeatureRequest(builder, triggerConfig.getHldsUserBehaviorFeatureList());
        }
        if (triggerConfig.getNonPolarUserFeatureList() != null) {
            buildFeatureRequest(builder, triggerConfig.getNonPolarUserFeatureList());
        }
        return builder.setDeviceType(UserServiceRequestProto.DeviceType.PIN)
            .addResUserDeviceType(UserServiceRequestProto.ResUserDeviceType.CURRENT_PIN)
            .setErrorPolicy(UserServiceRequestProto.ErrorPolicy.IGNORE)
            .setPin(getPin())
            .build();
    }

    private void buildFeatureRequest(UserServiceRequestProto.UserServiceRequest.Builder builder,
            UserFeatureListConfig featureList) {
        builder.addReqFieldInfo(UserServiceRequestProto.ReqFieldInfo.newBuilder()
            .setLevelOneFieldId(featureList.getLevelOneId())
            .addAllLevelTwoFieldId(featureList.getFeatureList()
                .stream()
                .map(this::buildLevelTwoField)
                .filter(Objects::nonNull)
                .collect(Collectors.toList()))
            .build());
    }

    private UserServiceRequestProto.Field buildLevelTwoField(SingleFeatureConfig config) {
        if (config == null || config.getLevelTwoId() == null || config.getFeatureName() == null) {
            return null;
        }
        else {
            return UserServiceRequestProto.Field.newBuilder().setFieldId(config.getLevelTwoId()).build();
        }
    }

    @Override
    public Opt16<Map<String, Map<String, Object>>> invoke(
            UserServiceRequestProto.UserServiceRequest userServiceRequest) {
        return Opt16.ofNullable(getData(userServiceRequest));
    }

    public Map<String, Map<String, Object>> getData(UserServiceRequestProto.UserServiceRequest userServiceRequest) {
        return getUADSTriggerResult(userServiceRequest);
    }

    protected Map<String, Map<String, Object>> getUADSTriggerResult(
            UserServiceRequestProto.UserServiceRequest userServiceRequest) {
        try {
            if (recallConfig.getCache()) {
                CommonCacheWrapper<String, Map<String, Map<String, Object>>> cache = CommonCacheFactory.getInstance()
                    .getCache(recallConfig.getCacheConfig());
                if (null == cache) {
                    return getTriggerResult(userServiceRequest);
                }
                else {
                    List<String> keys = Collections.singletonList(getPin());
                    List<String> noCacheKeysWrapper = new ArrayList<>();
                    MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                            RecallMonitorUtils.getEnvUmpKey(cacheHitUmpKey), ContextUtils.getGraphId(),
                            MetricTag.of("nodeId", ContextUtils.getNodeId()));
                    Map<String, Map<String, Map<String, Object>>> valueMap = cache.getAll(keys, noKeys -> {
                        List<String> currentNoCacheKeys = Lists.newArrayList(noKeys);
                        if (TraceUtils.isTraceDebug()) {
                            noCacheKeysWrapper.addAll(currentNoCacheKeys);
                        }
                        Map<String, Map<String, Object>> result = getTriggerResult(userServiceRequest);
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
                return getTriggerResult(userServiceRequest);
            }
        }
        catch (Exception e) {
            throw new RuntimeException("get uads trigger result error", e);
        }
    }

    private UserServiceRequestProto.UserServiceResponse doRequest(
            UserServiceRequestProto.UserServiceRequest userServiceRequest) {
        UserServiceRequestProto.UserServiceResponse response;
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(commonUADSTriggerRequestUmpKey), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            response = ((UserDataService) getService()).getData(userServiceRequest);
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
            else {
                LogUtil.warn("调用UserDataService失败", e);
            }
            return null;
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
        if (!response.hasResCode() || !response.getResCode().equals(UserServiceRequestProto.ResCode.SUCCESS)) {
            LogUtil.warn("从统一数据服务中心获取用户({})用户特征失败. msg={}", getPin(), response.getMsg());
            return null;
        }
        if (!response.hasPinData()) {
            LogUtil.warn("从统一数据服务中心获取用户({})用户特征失败,没有找到pinData, msg={}", getPin(), response.getMsg());
            return null;
        }
        UserServiceRequestProto.UserRawInfo userRawInfo = response.getPinData();
        if (!userRawInfo.hasDeviceInfo()) {
            LogUtil.warn("从统一数据服务中心获取用户({})用户特征失败,hasDeviceInfo 失败, msg={}", getPin(), response.getMsg());
            return null;
        }
        return response;
    }

    private Map<String, Map<String, Object>> getTriggerResult(
            UserServiceRequestProto.UserServiceRequest userServiceRequest) {
        UserServiceRequestProto.UserServiceResponse response = doRequest(userServiceRequest);
        if (response == null) {
            return Maps.newHashMap();
        }
        Map<String, Map<String, Object>> triggerResult = Maps.newHashMap();
        CommonUADSTriggerConfig triggerConfig = recallConfig.getUadsTriggerConfig();
        UserServiceRequestProto.UserRawInfo rawInfo = response.getPinData();
        if (!rawInfo.hasDeviceInfo()) {
            LogUtil.warn("lack device info, {}", getPin());
            return triggerResult;
        }
        UserInfoProto.UserInfo userInfo = rawInfo.getDeviceInfo();
        if (triggerConfig.getUserFeatureList() != null) {
            parseLevelTwoFeature(parseFromUserFeatureInfo(userInfo),
                    triggerResult.computeIfAbsent(triggerConfig.getUserFeatureList().getLevelOneId().toString(),
                            key -> Maps.newHashMap()),
                    triggerConfig.getUserFeatureList().getFeatureList());
        }
        if (triggerConfig.getUserBehaviorList() != null) {
            parseLevelTwoFeature(userInfo.getUserBehaviorInfo(),
                    triggerResult.computeIfAbsent(triggerConfig.getUserBehaviorList().getLevelOneId().toString(),
                            key -> Maps.newHashMap()),
                    triggerConfig.getUserBehaviorList().getFeatureList());
        }
        if (triggerConfig.getContentRecUserFeatureList() != null) {
            parseLevelTwoFeature(parseFromContentRecUserFeatureInfo(userInfo),
                    triggerResult.computeIfAbsent(
                            triggerConfig.getContentRecUserFeatureList().getLevelOneId().toString(),
                            key -> Maps.newHashMap()),
                    triggerConfig.getContentRecUserFeatureList().getFeatureList());
        }
        if (triggerConfig.getContentRecUserSeqFeatureList() != null) {
            parseLevelTwoFeature(parseFromContentRecUserSequence2FeatureInfo(userInfo),
                    triggerResult.computeIfAbsent(
                            triggerConfig.getContentRecUserSeqFeatureList().getLevelOneId().toString(),
                            key -> Maps.newHashMap()),
                    triggerConfig.getContentRecUserSeqFeatureList().getFeatureList());
        }
        if (triggerConfig.getHldsUserBehaviorFeatureList() != null) {
            parseLevelTwoFeature(userInfo.getHldsUserBehaviorFeatureInfo(),
                    triggerResult.computeIfAbsent(
                            triggerConfig.getHldsUserBehaviorFeatureList().getLevelOneId().toString(),
                            key -> Maps.newHashMap()),
                    triggerConfig.getHldsUserBehaviorFeatureList().getFeatureList());
        }
        if (triggerConfig.getNonPolarUserFeatureList() != null) {
            parseLevelTwoFeature(userInfo.getNonpolarUserFeatureInfo(),
                    triggerResult.computeIfAbsent(triggerConfig.getNonPolarUserFeatureList().getLevelOneId().toString(),
                            key -> Maps.newHashMap()),
                    triggerConfig.getNonPolarUserFeatureList().getFeatureList());
        }
        return triggerResult;
    }

    public Opt16<Map<String, Object>> responseParse(Opt16<Map<String, Map<String, Object>>> responseOpt) {
        return responseOpt.map(response -> {
            Map<String, Object> flat = new HashMap<>();
            for (Map<String, Object> inner : response.values()) {
                if (inner == null)
                    continue;
                for (Map.Entry<String, Object> e : inner.entrySet()) {
                    String key = e.getKey();
                    Object value = e.getValue();
                    if (flat.containsKey(key)) {
                        throw new IllegalArgumentException("flat level two feature duplicate key found: " + key);
                    }
                    flat.put(key, value);
                }
            }
            return flat;
        });
    }

    public UserFeatureInfoProto.UserFeatureInfo parseFromUserFeatureInfo(UserInfoProto.UserInfo userInfo) {
        try {
            return UserFeatureInfoProto.UserFeatureInfo.parseFrom(userInfo.getUserFeatureInfo());
        }
        catch (Exception e) {
            throw new RuntimeException("parse user feature info error", e);
        }
    }

    public ContentRecUserFeatureInfoProto.ContentRecUserFeatureInfo parseFromContentRecUserFeatureInfo(
            UserInfoProto.UserInfo userInfo) {
        try {
            return ContentRecUserFeatureInfoProto.ContentRecUserFeatureInfo
                .parseFrom(userInfo.getContentRecUserFeatureInfo());
        }
        catch (Exception e) {
            LogUtil.error("{} parse content rec user feature info error", ContextUtils.getNodeId(), e);
        }
        return null;
    }

    public ContentRecUserSequence2FeatureInfoProto.ContentRecUserSequence2FeatureInfo parseFromContentRecUserSequence2FeatureInfo(
            UserInfoProto.UserInfo userInfo) {
        try {
            return ContentRecUserSequence2FeatureInfoProto.ContentRecUserSequence2FeatureInfo
                .parseFrom(userInfo.getContentRecUserFeatureInfo());
        }
        catch (Exception e) {
            LogUtil.error("{} parse content rec user sequence feature info error", ContextUtils.getNodeId(), e);
        }
        return null;
    }

    public void parseLevelTwoFeature(AbstractMessage info, Map<String, Object> valueMap,
            List<SingleFeatureConfig> featureList) {
        if (info == null) {
            return;
        }
        try {
            Descriptors.Descriptor descriptorForType = info.getDescriptorForType();
            featureList.forEach(config -> {
                Descriptors.FieldDescriptor fieldByNumber = descriptorForType.findFieldByNumber(config.getLevelTwoId());
                if (fieldByNumber == null || (!fieldByNumber.isRepeated() && !info.hasField(fieldByNumber))) {
                    if (Debugger.isLocal()) {
                        LogUtil.error("feature is null : pin = {}, feature = {}", getPin(), config.getFeatureName());
                    }
                    return;
                }
                Object val = info.getField(fieldByNumber);
                if (val != null) {
                    if (val instanceof Collection && Opt16.ofNullable(config.getFieldMaxNum()).orElse(-1) > 0) {
                        valueMap.put(config.getFeatureName(),
                                ((Collection<?>) val).stream().limit(config.getFieldMaxNum()));
                    }
                    else {
                        valueMap.put(config.getFeatureName(), val);
                    }
                }
            });
        }
        catch (Exception e) {
            LogUtil.error("{} parse level two feature error", ContextUtils.getNodeId(), e);
        }
    }

}