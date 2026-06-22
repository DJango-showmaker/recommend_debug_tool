package com.jd.gie.content.recall.basic.operator.third;

import com.jd.datacenter.model.proto.user.UserServiceRequestProto;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.core.model.util.FieldNameEnumUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Data
@Slf4j
public class BehaviorUserFeatureInvoker extends RecallUserFeatureInvoker {

    private Map<FieldNameEnum, Integer> dimensionLimitMap;

    public BehaviorUserFeatureInvoker() {
        super();
    }

    public BehaviorUserFeatureInvoker(String source) {
        super(source);
    }

    public BehaviorUserFeatureInvoker(String source, String pin) {
        super(source, pin);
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
        return builder
            .addAllReqFieldInfo(getFeatures().stream()
                .collect(Collectors.groupingBy(FieldNameEnumUtils::getAliasLevelOne,
                        Collectors.mapping(x -> x, Collectors.toList())))
                .entrySet()
                .stream()
                .map(entry -> UserServiceRequestProto.ReqFieldInfo.newBuilder()
                    .setLevelOneFieldId(entry.getKey())
                    .addAllLevelTwoFieldId(entry.getValue()
                        .stream()
                        .map(this::buildLevelTwoField)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toList()))
                    .build())
                .collect(Collectors.toList()))
            .setDeviceType(UserServiceRequestProto.DeviceType.PIN)
            .addResUserDeviceType(UserServiceRequestProto.ResUserDeviceType.CURRENT_PIN)
            .setErrorPolicy(UserServiceRequestProto.ErrorPolicy.IGNORE)
            .setPin(getPin())
            .build();
    }

    private UserServiceRequestProto.Field buildLevelTwoField(FieldNameEnum field) {
        if (dimensionLimitMap == null || !dimensionLimitMap.containsKey(field)) {
            return UserServiceRequestProto.Field.newBuilder().setFieldId(field.getIndex()).build();
        }
        else {
            int fieldMaxNum = dimensionLimitMap.get(field);
            if (fieldMaxNum == 0) {
                return null;
            }
            return UserServiceRequestProto.Field.newBuilder()
                .setFieldId(field.getIndex())
                .setFieldOption(UserServiceRequestProto.Field.FieldOption.newBuilder().setMaxNum(fieldMaxNum).build())
                .build();
        }
    }

}