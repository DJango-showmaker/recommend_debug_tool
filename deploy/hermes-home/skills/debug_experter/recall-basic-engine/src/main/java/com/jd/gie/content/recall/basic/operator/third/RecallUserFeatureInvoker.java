package com.jd.gie.content.recall.basic.operator.third;

import cn.hutool.core.map.MapBuilder;
import com.google.common.collect.Maps;
import com.google.protobuf.AbstractMessage;
import com.google.protobuf.Descriptors;
import com.jd.datacenter.model.proto.user.UserInfoProto;
import com.jd.datacenter.model.proto.user.UserServiceRequestProto;
import com.jd.gie.biz.uads.BizUserFeatures;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RecallMonitorUtils;
import com.jd.gie.content.recall.basic.operator.utils.TrivialLogUtil;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.core.model.util.Debugger;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.model.features.*;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.third.UserFeatureInvoker;
import com.jd.jsf.gd.error.ClientTimeoutException;
import com.jd.jsf.gd.error.RpcException;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.stream.Collectors;

@Data
@Slf4j
public class RecallUserFeatureInvoker extends UserFeatureInvoker {

    protected static final String userDataServiceRequestUmpKey = "recall.basic.user.data.service.request";

    public RecallUserFeatureInvoker() {
        super();
    }

    public RecallUserFeatureInvoker(String source) {
        super(source);
    }

    public RecallUserFeatureInvoker(String source, String pin) {
        super(source, pin);
    }

    @Override
    public Opt16<UserServiceRequestProto.UserServiceResponse> invoke(
            UserServiceRequestProto.UserServiceRequest userServiceRequest) {
        // 设置节点ID，用于日志追踪
        return Opt16.ofTry(() -> {
            MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                    RecallMonitorUtils.getEnvUmpKey(userDataServiceRequestUmpKey), ContextUtils.getGraphId(),
                    MetricTag.of("nodeId", ContextUtils.getNodeId()));
            try {
                return getData(userServiceRequest);
            }
            catch (Exception e) {
                MertricProvider.faultWatcher(watcher);
                throw e;
            }
            finally {
                MertricProvider.closeWatcher(watcher);
            }
        }, true).ifFail(e -> {
            if (e instanceof RpcException) {
                if (e.getCause() instanceof ClientTimeoutException) {
                    TrivialLogUtil.warn("调用UserDataService超时 e:{},processorId:{}", e.getMessage(),
                            ContextUtils.getNodeId());
                }
                else {
                    LogUtil.warn("调用UserDataService失败", e);
                }
            }
            else {
                LogUtil.warn("调用UserDataService失败", e);
            }
        }).ifPresent(response -> {
            if (!response.hasResCode() || !response.getResCode().equals(UserServiceRequestProto.ResCode.SUCCESS)) {
                LogUtil.warn("从统一数据服务中心获取用户({})用户特征失败. msg={}", getPin(), response.getMsg());
                return;
            }
            if (!response.hasPinData()) {
                LogUtil.warn("从统一数据服务中心获取用户({})用户特征失败,没有找到pinData, msg={}", getPin(), response.getMsg());
                return;
            }
            UserServiceRequestProto.UserRawInfo userRawInfo = response.getPinData();
            if (!userRawInfo.hasDeviceInfo()) {
                LogUtil.warn("从统一数据服务中心获取用户({})用户特征失败,hasDeviceInfo 失败, msg={}", getPin(), response.getMsg());
            }
        });
    }

    @Override
    public Opt16<Map<String, Map<FieldNameEnum, Object>>> responseParse(
            Opt16<UserServiceRequestProto.UserServiceResponse> responseOpt) {
        return responseOpt.filter(UserServiceRequestProto.UserServiceResponse::hasPinData)
            .map(UserServiceRequestProto.UserServiceResponse::getPinData)
            .filter(UserServiceRequestProto.UserRawInfo::hasDeviceInfo)
            .map(UserServiceRequestProto.UserRawInfo::getDeviceInfo)
            .map(userInfo -> {
                Map<FieldNameEnum, Object> valueMap = Maps.newHashMap();
                getFeatures().stream()
                    .collect(Collectors.groupingBy(FieldNameEnum::getClass,
                            Collectors.mapping(f -> f, Collectors.toList())))
                    .forEach((clz, fieldNameEnums) -> getLevelTwoInfo(clz, userInfo).ifPresent(info -> {
                        Descriptors.Descriptor descriptorForType = info.getDescriptorForType();
                        fieldNameEnums.forEach(fieldNameEnum -> {
                            Descriptors.FieldDescriptor fieldByNumber = descriptorForType
                                .findFieldByNumber(fieldNameEnum.getIndex());
                            if (fieldByNumber == null
                                    || (!fieldByNumber.isRepeated() && !info.hasField(fieldByNumber))) {
                                if (Debugger.isLocal()) {
                                    LogUtil.error("feature is null : pin = {}, feature = {}", getPin(),
                                            fieldNameEnum.getName());
                                }
                                return;
                            }
                            valueMap.put(fieldNameEnum, info.getField(fieldByNumber));
                        });
                    }));
                return valueMap;
            })
            .map(valueMap -> MapBuilder.<String, Map<FieldNameEnum, Object>>create().put(getPin(), valueMap).build());
    }

    private Opt16<AbstractMessage> getLevelTwoInfo(Class<? extends FieldNameEnum> clz,
            UserInfoProto.UserInfo userInfo) {
        if (clz == UserBehaviorFeature.class) {
            return Opt16.ofNullable(userInfo.getUserBehaviorInfo());
        }
        else if (clz == UserLabelFeature.class) {
            return Opt16.ofNullable(userInfo.getUserLabelInfo());
        }
        else if (clz == UserFeature.class) {
            return Opt16.ofTry(() -> parseFromUserFeatureInfo(userInfo));
        }
        else if (clz == ContentRecUserFeature.class || clz == BizUserFeatures.class) {
            return Opt16.ofTry(() -> parseFromContentRecUserFeatureInfo(userInfo));
        }
        else if (clz == ContentRecUser2Feature.class) {
            return Opt16.ofTry(() -> parseFromContentRecUserSequence2FeatureInfo(userInfo));
        }
        else if (clz == HuangLiuDaShouUserBehaviorFeature.class) {
            return Opt16.ofNullable(userInfo.getHldsUserBehaviorFeatureInfo());
        }
        else if (clz == NonpolarUserFeature.class) {
            return Opt16.ofNullable(userInfo.getNonpolarUserFeatureInfo());
        }
        LogUtil.error("Unsupported parsing type:{}.", clz);
        return Opt16.empty();
    }

}