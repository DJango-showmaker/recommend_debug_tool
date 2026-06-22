package com.jd.gie.content.recall.basic.operator.third;

import com.jd.datacenter.model.proto.item.ItemServiceRequestProto;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.core.model.util.FieldNameEnumUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 商品行为特征调用类
 */
@Data
@Slf4j
public class ItemFeatureInvoker extends RecallItemFeatureInvoker {

    public ItemFeatureInvoker() {
        super();
    }

    public ItemFeatureInvoker(String source) {
        super(source);
    }

    @Override
    public List<ItemServiceRequestProto.ItemServiceRequest> requestParse() {
        ItemServiceRequestProto.ItemServiceRequest.Builder builder = ItemServiceRequestProto.ItemServiceRequest
            .newBuilder();
        if (StringUtils.isNotEmpty(getToken())) {
            builder.setToken(getToken());
        }
        else {
            builder.setClientId(getClientId()).setPosId(getPosId());
        }

        builder.setItemType(getItemType());
        builder.setErrorPolicy(ItemServiceRequestProto.ErrorPolicy.IGNORE);
        List<ItemServiceRequestProto.ItemId> itemIds = getItemIds().stream()
            .map(id -> ItemServiceRequestProto.ItemId.newBuilder().setInt64Val(id).build())
            .collect(Collectors.toList());
        builder.addAllItemId(itemIds);

        List<ItemServiceRequestProto.ReqFieldInfo> reqFieldInfoList = new ArrayList<>();
        Map<Integer, List<FieldNameEnum>> collect = getFeatures().stream()
            .collect(Collectors.groupingBy(FieldNameEnumUtils::getAliasLevelOne,
                    Collectors.mapping(x -> x, Collectors.toList())));
        for (Map.Entry<Integer, List<FieldNameEnum>> entry : collect.entrySet()) {
            Integer levelOne = entry.getKey();
            List<ItemServiceRequestProto.Field> fields = entry.getValue()
                .stream()
                .map(FieldNameEnum::getIndex)
                .map(level2 -> ItemServiceRequestProto.Field.newBuilder().setFieldId(level2).build())
                .collect(Collectors.toList());
            ItemServiceRequestProto.ReqFieldInfo reqFieldInfo = ItemServiceRequestProto.ReqFieldInfo.newBuilder()
                .setLevelOneFieldId(levelOne) // 设置一级视图
                .addAllLevelTwoField(fields)
                .build(); // 设置二级视图
            reqFieldInfoList.add(reqFieldInfo);
        }
        builder.addAllReqFieldInfo(reqFieldInfoList);
        return List.of(builder.build());
    }

}