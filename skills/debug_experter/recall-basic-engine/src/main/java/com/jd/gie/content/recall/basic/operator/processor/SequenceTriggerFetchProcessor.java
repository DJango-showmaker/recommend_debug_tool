package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.lang.Opt;
import cn.hutool.core.lang.Pair;
import com.alibaba.fastjson2.JSONObject;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.RecallUserFeatureInvoker;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.core.model.util.FieldNameEnumUtils;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.cache.CacheTypeEnum;
import com.jd.gie.framework.common.cache.KeyPair;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.common.CommonMethods;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brTriggerItem;

@Slf4j
@Data
public class SequenceTriggerFetchProcessor extends TriggerFetchProcessor {

    private static String behavior_emit_format = "user_behavior_%s_sequence_trigger";

    private List<String> seqTypeList;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        for (int i = 0; i < vertex.getAnonymousEmitSize(); i++) {
            vertex.getAnonymousEmit(i).declareType(MaterialItems.class);
        }
        return true;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        return true;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        Object seqWeights = processorConfig.get("seqTriggerWeights");
        Map<String, Map<String, List<String>>> behaviorSeqWeightsMap = JSONObject.from(seqWeights)
            .toJavaObject(Map.class);
        recallConfig.setSeqTriggerWeights(behaviorSeqWeightsMap);
        String seqType = (String) processorConfig.get("seqTypes");
        seqTypeList = Arrays.asList(seqType.split(","));
        return recallConfig;
    }

    @Override
    public int doProcess() {
        List<FieldNameEnum> featureEnums = new ArrayList<>();
        Map<String, Double> fieldWeights = new HashMap<>();
        if (recallConfig.getSeqTriggerWeights() != null) {
            featureEnums.addAll(recallConfig.getSeqTriggerWeights()
                .entrySet()
                .stream()
                .flatMap(x -> x.getValue().entrySet().stream().flatMap(o -> {
                    Double weight = NumberUtils.parseDouble(o.getKey());
                    return o.getValue().stream().map(t -> {
                        fieldWeights.put(t, weight);
                        return FieldNameEnumUtils.getFieldName(t);
                    });
                }))
                .collect(Collectors.toList()));
        }
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);

        RecallUserFeatureInvoker userFeatureInvoker = new RecallUserFeatureInvoker(
                recallConfig.getDataSource(processContext));
        userFeatureInvoker.setFeatures(featureEnums);
        userFeatureInvoker.setPin(processContext.getRequest().getPin());
        userFeatureInvoker.setBizId(processContext.getRequest().getBizId());
        Row userInfo = Opt.ofNullable(processContext.getRequest().getPin())
            .filter(StringUtils::hasText)
            .map(pin -> recallConfig.getCache()
                    ? CommonMethods.addFeaturesWithCache(userFeatureInvoker,
                            Lists.newArrayList(KeyPair.from(pin, featureEnums)), CacheTypeEnum.USER_FEATURE)
                    : userFeatureInvoker.doInvoke().orElse(Maps.newHashMap()))
            .filter(map -> !CollectionUtils.isEmpty(map))
            .map(map -> {
                Map.Entry<String, Map<FieldNameEnum, Object>> entry = map.entrySet().iterator().next();
                return new Row().setId(entry.getKey()).putEnumKeyMap(entry.getValue());
            })
            .orElse(new Row());

        for (int i = 0; i < vertex.getAnonymousEmitSize(); i++) {
            String seqType = seqTypeList.get(i);
            Map<String, List<String>> seqInfo = recallConfig.getSeqTriggerWeights().get(seqType);
            String outputName = String.format(behavior_emit_format, seqType);
            List<SimpleDoc> items = parseOneTypeTrigger(seqInfo, userInfo, fieldWeights, getTriggerType(seqType));
            LogUtil.info("{} recall {} count:{}", vertex.toString(), outputName, items == null ? 0 : items.size());
            MaterialItems emitItem = new MaterialItems(items);
            if (emitOutputData(new MaterialItems(items), i, MaterialItems.class, emitItem.getOutputCount()) != 0) {
                LogUtil.error("emit {} failed", outputName);
            }
        }
        return 0;
    }

    private TriggerType getTriggerType(String behaviorName) {
        if ("cid3".equals(behaviorName)) {
            return TriggerType.CID3;
        }
        else if ("shop".equals(behaviorName)) {
            return TriggerType.SHOP;
        }
        else if ("brand".equals(behaviorName)) {
            return TriggerType.BRAND;
        }
        else if ("sku".equals(behaviorName)) {
            return TriggerType.SKU;
        }
        else {
            LogUtil.warn("not support behavior type:{}", behaviorName);
        }
        return null;
    }

    private List<SimpleDoc> parseOneTypeTrigger(Map<String, List<String>> seqTriggers, Row userInfo,
            Map<String, Double> fieldWeights, TriggerType triggerType) {
        CommonRecallConfig recallConfig = getRecallConfig();
        if ("index".equals(recallConfig.getTriggerSortStrategy())) {
            return parseTriggerIndexOrder(seqTriggers, userInfo, fieldWeights, triggerType);
        }
        else if ("rank".equals(recallConfig.getTriggerSortStrategy())) {
            return parseTriggerSorted(seqTriggers, userInfo, fieldWeights, triggerType);
        }
        else if ("random".equals(recallConfig.getTriggerSortStrategy())) {
            return parseTriggerRandom(seqTriggers, userInfo, fieldWeights, triggerType);
        }
        else {
            LogUtil.warn("not support trigger sort strategy type:{}", recallConfig.getTriggerSortStrategy());
            return parseTriggerIndexOrder(seqTriggers, userInfo, fieldWeights, triggerType);
        }
    }

    private List<SimpleDoc> parseTriggerSorted(Map<String, List<String>> seqTriggers, Row userInfo,
            Map<String, Double> fieldWeights, TriggerType triggerType) {
        List<Pair<String, Double>> sortedFields = seqTriggers.values()
            .stream()
            .flatMap(strings -> strings.stream().map(t -> Pair.of(t, fieldWeights.getOrDefault(t, 0.0))))
            .sorted((o1, o2) -> Double.compare(o2.getValue(), o1.getValue()))
            .collect(Collectors.toList());

        List<SimpleDoc> items = new ArrayList<>(127);
        int triggerCount = getSeqTriggerCount(triggerType);
        for (Pair<String, Double> fieldInfo : sortedFields) {
            String fieldName = fieldInfo.getKey();
            FieldNameEnum field = FieldNameEnumUtils.getFieldName(fieldName);
            Double triggerScore = fieldInfo.getValue();
            if (field.getFieldType() == FieldNameEnum.FieldType.LIST) {
                List<Long> values = userInfo.getFieldValue(field);
                if (!CollectionUtils.isEmpty(values)) {
                    for (Long value : values) {
                        TriggerItem item = new TriggerItem();
                        item.triggerKey(value.toString());
                        item.triggerScore(triggerScore);
                        item.triggerType(triggerType);
                        SimpleDoc r = new SimpleDoc();
                        r.setFieldValue(brTriggerItem, item);
                        items.add(r);
                        if (triggerCount > 0 && items.size() >= triggerCount) {
                            break;
                        }
                    }
                }
            }
            else {
                LogUtil.error("not support uads field type:{}", field.getFieldType().name());
            }
            if (triggerCount > 0 && items.size() >= triggerCount) {
                LogUtil.debug("trigger count {} satisfied", triggerCount);
                break;
            }
        }
        return items;
    }

    private List<SimpleDoc> parseTriggerRandom(Map<String, List<String>> seqTriggers, Row userInfo,
            Map<String, Double> fieldWeights, TriggerType triggerType) {
        List<SimpleDoc> items = seqTriggers.entrySet()
            .stream()
            .parallel()
            .flatMap(x -> x.getValue().stream().flatMap(o -> {
                FieldNameEnum field = FieldNameEnumUtils.getFieldName(o);
                Double triggerScore = fieldWeights.getOrDefault(o, 0.0);
                if (field.getFieldType() == FieldNameEnum.FieldType.LIST) {
                    List<Long> values = userInfo.getFieldValue(field);
                    if (!CollectionUtils.isEmpty(values)) {
                        return values.stream().map(t -> {
                            TriggerItem item = new TriggerItem();
                            item.triggerKey(t.toString());
                            item.triggerScore(triggerScore);
                            item.triggerType(triggerType);
                            SimpleDoc r = new SimpleDoc();
                            r.setFieldValue(brTriggerItem, item);
                            return r;
                        });
                    }
                }
                else {
                    LogUtil.error("not support uads field type:{}", field.getFieldType().name());
                }
                return Stream.empty();
            }))
            .collect(Collectors.toList());
        int triggerCount = getSeqTriggerCount(triggerType);
        if (triggerCount > 0 && items.size() > triggerCount) {
            if (items.size() > triggerCount * 5) {
                List<SimpleDoc> sampled = new ArrayList<>(triggerCount);
                Set<Integer> indices = new HashSet<>();
                ThreadLocalRandom random = ThreadLocalRandom.current();
                while (indices.size() < triggerCount) {
                    indices.add(random.nextInt(items.size()));
                }
                for (int idx : indices) {
                    sampled.add(items.get(idx));
                }
                items = sampled;
            }
            else {
                Collections.shuffle(items);
                items = items.subList(0, triggerCount);
            }
        }
        return items;
    }

    private List<SimpleDoc> parseTriggerIndexOrder(Map<String, List<String>> seqTriggers, Row userInfo,
            Map<String, Double> fieldWeights, TriggerType triggerType) {
        List<SimpleDoc> items = new ArrayList<>(127);
        int triggerCount = getSeqTriggerCount(triggerType);
        for (Map.Entry<String, List<String>> entry : seqTriggers.entrySet()) {
            for (String fieldName : entry.getValue()) {
                FieldNameEnum field = FieldNameEnumUtils.getFieldName(fieldName);
                Double triggerScore = fieldWeights.getOrDefault(fieldName, 0.0);
                if (field.getFieldType() == FieldNameEnum.FieldType.LIST) {
                    List<Long> values = userInfo.getFieldValue(field);
                    if (!CollectionUtils.isEmpty(values)) {
                        for (Long value : values) {
                            TriggerItem item = new TriggerItem();
                            item.triggerKey(value.toString());
                            item.triggerScore(triggerScore);
                            item.triggerType(triggerType);
                            SimpleDoc r = new SimpleDoc();
                            r.setFieldValue(brTriggerItem, item);
                            items.add(r);
                            if (triggerCount > 0 && items.size() >= triggerCount) {
                                break;
                            }
                        }
                    }
                }
                else {
                    LogUtil.error("not support uads field type:{}", field.getFieldType().name());
                }
                if (triggerCount > 0 && items.size() >= triggerCount) {
                    LogUtil.debug("trigger count {} satisfied", triggerCount);
                    break;
                }
            }
            if (triggerCount > 0 && items.size() >= triggerCount) {
                LogUtil.debug("trigger count {} satisfied", triggerCount);
                break;
            }
        }
        return items;
    }

    private Integer getSeqTriggerCount(TriggerType triggerType) {
        return Opt16.ofNullable(recallConfig.getMultiTriggerCount())
            .map(x -> x.get(triggerType.getTriggerName()))
            .orElse(recallConfig.getTriggerCount());
    }

}
