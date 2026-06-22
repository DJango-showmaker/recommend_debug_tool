package com.jd.gie.content.recall.basic.operator.processor.common;

import com.fasterxml.jackson.core.type.TypeReference;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.ObjectMapperUtils;
import com.jd.gie.content.recall.basic.operator.utils.RecallUtils;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.recall.entity.RecallItem;
import com.jd.rec.anyflow.*;
import lombok.Data;
import one.util.streamex.StreamEx;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Data
public class AdaptorResultDimTransProcessor extends AbstractSimpleDataProcessor {

    @Depend(name = "adaptor_result", type = List.class)
    private InputData<List<RecallItem>> inputData;

    @Emit(name = "basic_recall_result", type = List.class)
    private OutputData<List<RecallItem>> outputData;

    private String sKeyFieldName;

    private CommonRecallConfig recallConfig;

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        Map<String, Object> dimTransConfig = (Map<String, Object>) processorConfig.get(vertex.getName());
        sKeyFieldName = (String) dimTransConfig.get("skey");
        return processorConfig;
    }

    @Override
    public int doProcess() {
        List<RecallItem> input = inputData.getValue();
        if (CollectionUtils.isEmpty(input)) {
            try (Committer<List<RecallItem>> committer = (Committer<List<RecallItem>>) (Object) outputData
                .emit(List.class)) {
                committer.setValue(input);
            }
            return 0;
        }
        List<RecallItem> output = input.stream().flatMap(o -> {
            String sKeyStr = o.getExtInfo().get(sKeyFieldName);
            String itemId = o.getItemId();
            if (sKeyStr == null) {
                return StreamEx.empty();
            }
            else {
                List<String> sKeyList;
                try {
                    sKeyList = ObjectMapperUtils.mapper.readValue(sKeyStr, new TypeReference<>() {
                    });
                }
                catch (Exception ignored) {
                    sKeyList = Collections.singletonList(sKeyStr);
                }
                return sKeyList.stream().map(t -> {
                    RecallItem tempItem = RecallUtils.cloneRecallItem(o);
                    tempItem.setItemKey(itemId + "_" + t);
                    tempItem.getExtInfo().put(sKeyFieldName, t);
                    return tempItem;
                });
            }
        }).collect(Collectors.toList());
        return emitOutputData(output, 0, List.class, output.size());
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.ADAPTOR;
    }

}
