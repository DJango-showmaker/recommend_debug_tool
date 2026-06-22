package com.jd.gie.content.recall.basic.operator.processor;

import com.google.common.collect.Maps;
import com.google.protobuf.ByteString;
import com.google.protobuf.GeneratedMessageV3;
import com.jd.fastjson.JSON;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.data.CommonUADSTriggerConfig;
import com.jd.gie.content.recall.basic.model.data.FeatureFlatConfig;
import com.jd.gie.content.recall.basic.model.data.TriggerInfo;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.CommonUADSTriggerInvoker;
import com.jd.gie.content.recall.basic.operator.third.CommonUADSTriggerV2Invoker;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.enums.Type;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.uads.common.sequence.MapDataTable;
import com.jd.uads.common.sequence.Schema;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Data
public class CommonUADSTriggerProcessor extends TriggerFetchProcessor {

    private static final Map<String, Schema> jsonFeatureSchemaMap = Maps.newHashMap();

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        declareAllAnonymousEmitType(MaterialItems.class);
        return true;
    }

    @Override
    protected CommonRecallConfig doInitProcessorConfig(Map<String, Object> processorConfig,
            CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        recallConfig.setUadsTriggerConfig(JSON.parseObject(
                JSON.toJSONString(processorConfig.get("uads_user_trigger_config")), CommonUADSTriggerConfig.class));
        recallConfig.setMatchName((String) processorConfig.getOrDefault(ConstantsConfig.MATCH_NAME, ""));
        return recallConfig;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = vertex.getAnonymousDependency(0).getTarget().getValue();

        Map<String, Object> result;
        if (recallConfig.getUadsTriggerConfig().getFeatureIdMapping() != null) {
            CommonUADSTriggerV2Invoker invoker = new CommonUADSTriggerV2Invoker(
                    recallConfig.getDataSource(processContext));
            invoker.setPin(processContext.getRequest().getPin());
            invoker.setRecallConfig(recallConfig);
            invoker.setUseUADSNewSdk(recallConfig.getUadsTriggerConfig().isUseNewSdk());
            invoker.buildParam();
            result = invoker.doInvoke().orElse(Maps.newHashMap());
        }
        else {
            CommonUADSTriggerInvoker invoker = new CommonUADSTriggerInvoker(recallConfig.getDataSource(processContext));
            invoker.setPin(processContext.getRequest().getPin());
            invoker.setRecallConfig(recallConfig);
            invoker.buildParam();
            result = invoker.doInvoke().orElse(Maps.newHashMap());
        }
        List<String> outputFeatureList = recallConfig.getUadsTriggerConfig().getOutputFeatureList();
        for (int idx = 0; idx < outputFeatureList.size();) {
            String featureName = outputFeatureList.get(idx);
            List<MaterialItems> triggerItems = limitTriggerItems(transToTriggerItems(result.get(featureName),
                    featureName, recallConfig.getUadsTriggerConfig().getTriggerInfoMap().get(featureName)));
            if (triggerItems != null) {
                for (MaterialItems items : triggerItems) {
                    emitOutputData(items, idx, MaterialItems.class, items.getOutputCount());
                    idx++;
                }
            }
            else {
                MaterialItems emptyItems = new MaterialItems(Collections.emptyList());
                emitOutputData(emptyItems, idx, MaterialItems.class, 0);
                idx++;
            }
        }
        return 0;
    }

    private List<MaterialItems> limitTriggerItems(List<MaterialItems> triggerItems) {
        Integer triggerCount = getRecallConfig().getTriggerCount();
        if (triggerItems == null || triggerCount == null || triggerCount <= 0) {
            return triggerItems;
        }
        return triggerItems.stream().map(items -> limitTriggerItems(items, triggerCount)).collect(Collectors.toList());
    }

    private MaterialItems limitTriggerItems(MaterialItems items, int triggerCount) {
        if (items == null || items.getOutputCount() <= triggerCount) {
            return items;
        }
        return new MaterialItems(items.data().stream().limit(triggerCount).collect(Collectors.toList()));
    }

    private List<MaterialItems> transToTriggerItems(Object obj, String featureName, TriggerInfo triggerInfo) {
        double defaultTriggerScore = 1.0;
        if (obj == null) {
            return null;
        }
        if (obj instanceof List) {
            if (jsonFeatureSchemaMap.containsKey(featureName)) {
                FeatureFlatConfig config = recallConfig.getUadsTriggerConfig()
                    .getSeqFeatureFlattenMap()
                    .get(featureName);
                Schema featureSchema = jsonFeatureSchemaMap.get(featureName);
                List<Map<String, Object>> seqFeatures = ((List<?>) obj).stream()
                    .map(x -> MapDataTable.parseFrom(featureSchema, ((ByteString) x).toByteArray()))
                    .flatMap(e -> e.stream().map(HashMap::new))
                    .collect(Collectors.toList());
                return flattenSeqFeatureToTriggerItem(seqFeatures, config, featureName, triggerInfo,
                        defaultTriggerScore);
            }
            else if (recallConfig.getUadsTriggerConfig().getProtoFeatureSchemaMap().containsKey(featureName)) {
                FeatureFlatConfig config = recallConfig.getUadsTriggerConfig()
                    .getSeqFeatureFlattenMap()
                    .get(featureName);
                List<?> tempList = (List<?>) obj;
                if (tempList.isEmpty()) {
                    return config.getFlattenList()
                        .stream()
                        .map(e -> Collections.<TriggerItem>emptyList())
                        .map(MaterialItems::fromTriggerItems)
                        .collect(Collectors.toList());
                }
                Object tempObj = tempList.get(0);
                if (!isProtoMessage(tempObj)) {
                    throw new RuntimeException("feature value not proto message" + tempObj.getClass());
                }
                Map<String, String> featureSchema = recallConfig.getUadsTriggerConfig()
                    .getProtoFeatureSchemaMap()
                    .get(featureName);
                List<Map<String, Object>> seqFeatures = ((List<?>) obj).stream()
                    .map(x -> ((GeneratedMessageV3) x).getAllFields()
                        .entrySet()
                        .stream()
                        .collect(Collectors.toMap(t -> t.getKey().getName(), Map.Entry::getValue)))
                    .map(t -> t.entrySet()
                        .stream()
                        .filter(e -> featureSchema.containsKey(e.getKey()))
                        .collect(Collectors.toMap(e -> featureSchema.get(e.getKey()), Map.Entry::getValue)))
                    .collect(Collectors.toList());
                return flattenSeqFeatureToTriggerItem(seqFeatures, config, featureName, triggerInfo,
                        defaultTriggerScore);
            }
            else {
                List<TriggerItem> items = ((List<?>) obj).stream()
                    .map(Object::toString)
                    .map(t -> buildTriggerItem(t, featureName, triggerInfo.getTriggerType(), defaultTriggerScore,
                            triggerInfo.getType()))
                    .collect(Collectors.toList());
                return Collections.singletonList(MaterialItems.fromTriggerItems(items));
            }
        }
        else {
            FeatureFlatConfig config = recallConfig.getUadsTriggerConfig().getSeqFeatureFlattenMap().get(featureName);
            TriggerItem item = buildTriggerItem(obj.toString(), featureName, triggerInfo.getTriggerType(),
                    defaultTriggerScore, triggerInfo.getType());
            if (config != null) {
                return config.getFlattenList()
                    .stream()
                    .map(e -> Collections.singletonList(item))
                    .map(MaterialItems::fromTriggerItems)
                    .collect(Collectors.toList());
            }
            else {
                return Collections.singletonList(MaterialItems.fromTriggerItems(Collections.singletonList(item)));
            }
        }
    }

    private static boolean isProtoMessage(Object obj) {
        return obj instanceof com.google.protobuf.Message;
    }

    private TriggerItem buildTriggerItem(String triggerKey, String triggerName, TriggerType triggerType,
            double triggerScore, Type type) {
        return new TriggerItem().triggerKey(triggerKey)
            .triggerName(getTriggerName(triggerName))
            .triggerType(triggerType)
            .triggerScore(triggerScore)
            .type(type);
    }

    private String getTriggerName(String featureName) {
        String matchName = getRecallConfig().getMatchName();
        return matchName == null || matchName.isEmpty() ? featureName : matchName;
    }

    private List<MaterialItems> flattenSeqFeatureToTriggerItem(List<Map<String, Object>> seqFeatures,
            FeatureFlatConfig config, String featureName, TriggerInfo triggerInfo, double defaultTriggerScore) {
        long curTime = System.currentTimeMillis();
        List<List<TriggerItem>> itemsList = config.getFlattenList().stream().map(e -> {
            Object value;
            if (e.getField().equals("ts")) {
                Object val = e.getValue();
                if (val instanceof Long) {
                    value = curTime - (Long) val;
                }
                else if (val instanceof Integer) {
                    value = curTime - (Integer) val;
                }
                else {
                    throw new RuntimeException("ts type error " + val.getClass());
                }
            }
            else {
                value = e.getValue();
            }
            return seqFeatures.stream()
                .filter(t -> e.getOperation().eval(t.get(e.getField()), value))
                .map(t -> t.get("triggerId"))
                .limit(Opt16.ofNullable(e.getFieldMaxNum()).orElse(10000))
                .map(t -> buildTriggerItem(t.toString(), featureName, triggerInfo.getTriggerType(), defaultTriggerScore,
                        triggerInfo.getType()))
                .collect(Collectors.toList());
        }).collect(Collectors.toList());
        return itemsList.stream().map(MaterialItems::fromTriggerItems).collect(Collectors.toList());

    }

}
