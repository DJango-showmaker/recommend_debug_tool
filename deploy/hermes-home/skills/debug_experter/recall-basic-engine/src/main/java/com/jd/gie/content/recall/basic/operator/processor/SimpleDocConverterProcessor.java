package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;
import static com.jd.gie.biz.BasicRecallFieldNameEnums.brTriggerItem;

@Slf4j
@Data
public class SimpleDocConverterProcessor extends FlowProcessor {

    private Map<String, String> fieldMapping;

    private String inputType;

    private String outputType;

    private CommonRecallConfig recallConfig;

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(MaterialItems.class);
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    protected int doProcess() {
        MaterialItems inputData = getAnonymousInput(MaterialItems.class, 0);
        if (inputData == null) {
            LogUtil.warn("input data is null");
            return emitOutputData(null, 0, MaterialItems.class, 0);
        }
        List<SimpleDoc> outputData = inputData.data().stream().map(doc -> {
            BasicRecallItem recallItem = doc.getFieldValue(brBasicRecallItem);
            if (recallItem != null) {
                return basicRecallItem2SimpleDoc(recallItem);
            }
            TriggerItem triggerItem = doc.getFieldValue(brTriggerItem);
            if (triggerItem != null) {
                return triggerItem2SimpleDoc(triggerItem);
            }
            return null;
        }).filter(Objects::nonNull).collect(Collectors.toList());
        return emitOutputData(new MaterialItems(outputData), 0, MaterialItems.class, outputData.size());
    }

    private SimpleDoc basicRecallItem2SimpleDoc(BasicRecallItem data) {
        return data.convertToSimpleDoc();
    }

    private SimpleDoc triggerItem2SimpleDoc(TriggerItem data) {
        return data.convertToSimpleDoc();
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.NORMAL;
    }

}
