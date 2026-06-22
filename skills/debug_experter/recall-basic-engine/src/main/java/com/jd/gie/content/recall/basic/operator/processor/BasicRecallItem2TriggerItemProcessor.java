package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;
import static com.jd.gie.biz.BasicRecallFieldNameEnums.brTriggerItem;

/**
 * 格式转换处理器 支持通过配置的字段映射规则，将输入Row的字段按路径提取并映射到输出Row的指定路径
 * 支持类型转换，可以将Row中的数据从inputType转换为outputType
 * <p>
 * 配置格式： { "inputType": "com.jd.gie.content.recall.basic.operator.third.BasicRecallItem",
 * "outputType": "com.jd.gie.content.recall.basic.operator.third.TriggerItem",
 * "fieldMapping": { "输入路径": "输出路径", "recallItemKey": "triggerKey", "matchScore":
 * "triggerScore" } }
 */
@Slf4j
public class BasicRecallItem2TriggerItemProcessor extends FlowProcessor {

    private static final String TRIGGER_TYPE_NAME = "triggerTypeName";

    private Map<String, String> fieldMapping;

    private String inputType;

    private String outputType;

    private TriggerType triggerType;

    @Getter
    private CommonRecallConfig recallConfig;

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        Object triggerTypeNameValue = processorConfig.get(TRIGGER_TYPE_NAME);
        if (triggerTypeNameValue == null) {
            triggerType = null;
            return null;
        }

        String triggerTypeName = triggerTypeNameValue.toString();
        triggerType = TriggerType.getByTriggerName(triggerTypeName);
        if (triggerType == null) {
            log.warn("invalid triggerTypeName:{}, node:{}", triggerTypeName, vertex.getName());
        }
        return null;
    }

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(MaterialItems.class);
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    // SimpleDoc(innerData={brBasicRecallItem={"jimKey":"live_feeds_sku2sku_100000038269","matchName":"sku2sku","matchPriority":0,"matchScore":86.275,"poolId":"","recallItemId":"100008422826","recallItemKey":"100008422826","triggerItem":{"timeStamp":0,"triggerKey":"100000038269"},"type":200,"valueScore":86.275}},
    // extData={})
    @Override
    protected int doProcess() {
        MaterialItems depItems = getInputData();
        depItems.data().forEach(e -> {
            BasicRecallItem fieldValue = e.getFieldValue(brBasicRecallItem);
            TriggerItem triggerItem = new TriggerItem();
            e.setFieldValue(brTriggerItem, triggerItem);
            triggerItem.triggerKey(fieldValue.recallItemId());
            // triggerItem.jimKey(fieldValue.jimKey());
            Double score = fieldValue.valueScore();
            if (score == null) {
                score = fieldValue.matchScore();
            }
            triggerItem.triggerScore(score);
            if (triggerType != null) {
                triggerItem.triggerType(triggerType);
            }
        });
        return emitOutputData(depItems, 0, MaterialItems.class, depItems.getOutputCount());
    }

    protected MaterialItems getInputData() {
        MaterialItems depItems;
        if (vertex.getAnonymousDependencySize() > 0) {
            List<SimpleDoc> data = new ArrayList<>();
            for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
                MaterialItems temp = getAnonymousInput(MaterialItems.class, i);
                if (temp != null && temp.data() != null) {
                    data.addAll(temp.data());
                }
            }
            depItems = new MaterialItems(data);
        }
        else {
            depItems = getNamedIndexInput(MaterialItems.class, 0);
        }
        return depItems;
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.NORMAL;
    }

}
