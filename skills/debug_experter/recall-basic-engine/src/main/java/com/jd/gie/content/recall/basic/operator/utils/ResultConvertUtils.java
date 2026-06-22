package com.jd.gie.content.recall.basic.operator.utils;

import com.google.common.collect.Maps;
import com.jd.gie.api.framework.entity.Result;
import com.jd.gie.content.recall.basic.model.data.TraceData;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.recall.entity.RecallItem;
import com.jd.ninen.recall.entity.ResponseBase;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
public class ResultConvertUtils {

    public static ResponseBase<List<RecallItem>> result2RecallItemResponse(Map<String, Object> userRequest,
            Result result) {
        ResponseBase<List<RecallItem>> responseBase = new ResponseBase<>();
        responseBase.setCode(result.getCode());
        responseBase.setMsg(result.getMsg());
        responseBase.setData(transformDataResult(userRequest, result.getData()));
        return responseBase;
    }

    public static ResponseBase result2Response(Map<String, Object> userRequest, Result result) {
        ResponseBase responseBase = new ResponseBase<>();
        responseBase.setCode(result.getCode());
        responseBase.setMsg(result.getMsg());
        Map<String, Object> outputData = new HashMap<>();
        outputData.put("data", transformDataResult(userRequest, result.getData()));
        outputData.put("trace", transformTraceResult(userRequest, result.getData()));
        responseBase.setData(outputData);
        return responseBase;
    }

    private static List<RecallItem> transformDataResult(Map<String, Object> request, Map<String, Object> result) {
        if (result != null && result.containsKey("data")) {
            List<Object> items = (List<Object>) result.get("data");
            if (CollectionUtils.isNotEmpty(items)) {
                return items.stream().map(x -> {
                    if (x instanceof RecallItem) {
                        return (RecallItem) x;
                    }
                    else if (x instanceof Row) {
                        RecallItem temp = new RecallItem();
                        temp.setItemId(((Row) x).getId());
                        temp.setAdditionalDataMap(Maps.newHashMap());
                        Row r = (Row) x;
                        for (Map.Entry<FieldNameEnum, Object> entry : r.data().entrySet()) {
                            if (entry.getKey().getName() == null) {
                                log.error("field {} key is null", entry.getKey());
                                continue;
                            }
                            if (entry.getValue() == null) {
                                log.error("field {} value is null", entry.getKey());
                                continue;
                            }
                            temp.getAdditionalDataMap().put(entry.getKey().getName(), entry.getValue().toString());
                        }
                        return temp;
                    }
                    else {
                        RecallItem temp = new RecallItem();
                        temp.setItemId(x.toString());
                        return temp;
                    }
                }).filter(Objects::nonNull).collect(Collectors.toList());
            }
        }
        return Collections.emptyList();
    }

    private static List<List<String>> transformTraceResult(Map<String, Object> request, Map<String, Object> result) {
        if (result != null && result.containsKey("traceLogs")) {
            List<TraceData> traceDataList = (List<TraceData>) result.get("traceLogs");
            TraceUtils.getContextTraceData().endTrace();
            return Opt16.ofNullable(traceDataList)
                .map(t -> t.stream().map(TraceData::serialize).collect(Collectors.toList()))
                .orElse(Collections.emptyList());
        }
        else {
            return Collections.emptyList();
        }
    }

}
