package com.jd.gie.content.recall.basic.operator.processor;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.ObjectMapperUtils;
import com.jd.gie.content.recall.basic.operator.utils.PVLogInfoUtils;
import com.jd.gie.content.recall.basic.operator.utils.RowUtils;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.enums.Type;
import com.jd.gie.framework.common.util.MapUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.recall.entity.RecallItem;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;
import static com.jd.gie.biz.BasicRecallFieldNameEnums.brDimension;

@Slf4j
@Data
public class RecallResultAdapterProcessor extends FlowProcessor {

    private List<String> outputExtraFields;

    private Map<String, String> defaultExtraFields;

    /**
     * 从 extData 取这些字段放入 reqKeys，配置为字段名列表
     */
    private List<String> reqKeysExtFields;

    private Map<String, String> fieldMapping;

    private Map<String, String> copyFields;

    /**
     * 格式配置类，存储格式类型和参数
     */
    private static class FormatConfig {

        final OutputValueFormat format;

        final String param;

        FormatConfig(OutputValueFormat format, String param) {
            this.format = format;
            this.param = param;
        }

    }

    private enum ExtValueTransformOp {

        /** 字面量全文替换，等价于 String.replace(from, to)，from 为 null 则不变 */
        REPLACE, TRIM,
        /** 在值前拼接 param */
        PREFIX,
        /** 在值后拼接 param */
        SUFFIX

    }

    private static final class ExtValueTransformRule {

        final String field;

        final ExtValueTransformOp op;

        /** replace: from；prefix/suffix: 要拼接的串 */
        final String param;

        /** replace: to */
        final String param2;

        ExtValueTransformRule(String field, ExtValueTransformOp op, String param, String param2) {
            this.field = field;
            this.op = op;
            this.param = param;
            this.param2 = param2;
        }

    }

    private Map<String, FormatConfig> outputFormatConfig = Collections.emptyMap();

    /**
     * 对 itemExt 中字段按顺序做字符串变换（在 mapping/copy/default 之后执行）
     */
    private List<ExtValueTransformRule> extValueTransforms = Collections.emptyList();

    private String copyIdToExt;

    private boolean needNameList;

    private boolean needKeyList;

    private boolean needTriggerInfo;

    private boolean needSearchInfo;

    private boolean outputAllExtra;

    private boolean needSortBeforeTruncate;

    private List<String> matchNameList = new ArrayList<>();

    private Map<String, Integer> matchNameIndexMap = new ConcurrentHashMap<>();

    private void addMatchName(String name) {
        if (matchNameIndexMap.containsKey(name)) {
            return;
        }
        matchNameList.add(name);
        matchNameIndexMap.put(name, matchNameList.size() - 1);
    }

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    public int config(Object originOption, Consumer<Object> option) {
        super.config(originOption, option);
        option.accept(originOption);
        return 0;
    }

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(MaterialItems.class);
        vertex.getAnonymousEmit(0).declareType(List.class);
        return true;
    }

    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        outputExtraFields = (List<String>) processorConfig.get(ConstantsConfig.OUTPUT_EXTRA_FIELDS);
        defaultExtraFields = (Map<String, String>) processorConfig.get(ConstantsConfig.DEFAULT_EXTRA_FIELDS);
        reqKeysExtFields = (List<String>) processorConfig.get(ConstantsConfig.REQ_KEYS_EXT_FIELDS);
        fieldMapping = (Map<String, String>) processorConfig.get(ConstantsConfig.FIELD_MAPPING);
        copyFields = (Map<String, String>) processorConfig.get(ConstantsConfig.COPY_FIELDS);
        outputFormatConfig = parseOutputConfig(processorConfig.get(ConstantsConfig.OUTPUT_FORMAT_CONFIG));
        copyIdToExt = (String) processorConfig.get("copyIdToExt");
        needNameList = "true".equals(processorConfig.getOrDefault("needNameList", "false"));
        needKeyList = "true".equals(processorConfig.getOrDefault("needKeyList", "false"));
        needTriggerInfo = "true".equals(processorConfig.getOrDefault("needTriggerInfo", "false"));
        outputAllExtra = "true".equals(processorConfig.getOrDefault("outputAllExtra", "false"));
        needSearchInfo = "true".equals(processorConfig.getOrDefault("needSearchInfo", "false"));
        needSortBeforeTruncate = "true".equals(processorConfig.getOrDefault("needSortBeforeTruncate", "false"));
        extValueTransforms = parseExtValueTransforms(processorConfig.get(ConstantsConfig.EXT_VALUE_TRANSFORMS));
        return null;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);
        MaterialItems depItems = getAnonymousInput(MaterialItems.class, 0);
        // 统计召回结果的分布，debug使用
        // List<BasicRecallItem> recallItems = depItems.data()
        // .stream()
        // .map(item -> ((BasicRecallItem) item.getInnerData().get(brBasicRecallItem)))
        // .collect(Collectors.toList());
        // // 统计每个match出现的次数，按次数从高到低排列
        // Map<String, Long> matchCountMap = recallItems.stream()
        // .map(BasicRecallItem::matchName)
        // .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        // List<Map.Entry<String, Long>> sortedMatches = matchCountMap.entrySet()
        // .stream()
        // .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
        // .collect(Collectors.toList());
        // // 统计每个优先级的trigger的召回量
        // Map<Integer, Long> triggerPriorityCount = recallItems.stream()
        // .map(item -> (Integer) item.getFieldValue("trigger_priority"))
        // .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        // List<Map.Entry<Integer, Long>> triggerPrioertyInfo =
        // triggerPriorityCount.entrySet()
        // .stream()
        // .sorted(Map.Entry.<Integer, Long>comparingByKey().reversed())
        // .collect(Collectors.toList());

        try {
            if (depItems != null) {
                List<RecallItem> result = buildRecallResult(processContext, depItems.data());
                return emitOutputData(result, 0, List.class, result.size());
            }
        }
        catch (Exception e) {
            LogUtil.error("format result error", e);
        }
        List<RecallItem> items = Collections.emptyList();
        return emitOutputData(items, 0, List.class, 0);
    }

    private List<Object> logAdaptorResult(BasicRecallItem recallItem) {
        List<Object> traceData = new ArrayList<>(8);
        traceData.add(recallItem.recallItemKey());

        String matchName = recallItem.matchName();
        addMatchName(matchName);
        traceData.add(matchNameIndexMap.get(matchName));

        if (CollectionUtils.isNotEmpty(recallItem.matchNameList())) {
            traceData.add(recallItem.matchNameList().stream().map(t -> {
                addMatchName(t);
                return matchNameIndexMap.get(t);
            }));
        }
        else {
            traceData.add(Collections.emptyList());
        }
        return traceData;
    }

    private List<Object> logAdaptorResultV2(BasicRecallItem recallItem, Map<String, Integer> matchNameIndexMap) {
        List<Object> traceData = new ArrayList<>(8);
        traceData.add(recallItem.recallItemKey());
        traceData.add(matchNameIndexMap.getOrDefault(recallItem.matchName(), -1));

        if (CollectionUtils.isNotEmpty(recallItem.matchNameList())) {
            traceData.add(recallItem.matchNameList()
                .stream()
                .map(t -> matchNameIndexMap.getOrDefault(t, -1))
                .collect(Collectors.toList()));
        }
        else {
            traceData.add(Collections.emptyList());
        }
        traceData.add(Optional.ofNullable(recallItem.triggerItem()).map(TriggerItem::triggerKey).orElse(""));
        return traceData;

    }

    private List<RecallItem> buildRecallResult(ProcessContext processContext, List<SimpleDoc> itemList) {
        int reqReturnCount = Opt16
            .ofNullable(ProcessContextUtil.getValueFromProcessContext(processContext, "recallCount"))
            .map(x -> NumberUtils.parseNumber(String.valueOf(x), Integer.class))
            .orElse(itemList.size());
        int returnCount = Math.min(itemList.size(), reqReturnCount);
        List<SimpleDoc> resultList;
        if (needSortBeforeTruncate) {
            // 排序截断topn
            resultList = itemList.stream()
                .sorted(Comparator.comparingDouble(SimpleDoc::getScore).reversed())
                .limit(returnCount)
                .collect(Collectors.toList());
        }
        else {
            resultList = itemList.subList(0, returnCount);
        }
        if (getOriginConfig() != null
                && "true".equals(getOriginConfig().getOrDefault(ConstantsConfig.NEED_LOG_ADAPTOR_RECALL_TRACE, ""))) {
            Set<String> matchNameSet = resultList.stream()
                .map(t -> t.<BasicRecallItem>getFieldValue(brBasicRecallItem))
                .map(BasicRecallItem::matchName)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
            matchNameSet.addAll(resultList.stream()
                .map(t -> t.<BasicRecallItem>getFieldValue(brBasicRecallItem))
                .map(BasicRecallItem::matchNameList)
                .filter(Objects::nonNull)
                .flatMap(Collection::stream)
                .collect(Collectors.toSet()));
            List<String> matchNameList = new ArrayList<>(matchNameSet);
            Map<String, Integer> matchNameIndexMap = new HashMap<>();
            for (int i = 0; i < matchNameList.size(); i++) {
                matchNameIndexMap.put(matchNameList.get(i), i);
            }
            PVLogInfoUtils.log("matchNameList", matchNameList);
            PVLogInfoUtils.log("matchNameIndexMap", matchNameIndexMap);
            PVLogInfoUtils.logAsync("recall_result", () -> resultList.stream().map(t -> {
                BasicRecallItem recallItem = t.getFieldValue(brBasicRecallItem);
                return logAdaptorResultV2(recallItem, matchNameIndexMap);
            }).collect(Collectors.toList()));
        }
        else {
            PVLogInfoUtils.logAsync("recall_result",
                    () -> resultList.stream()
                        .map(t -> t.<BasicRecallItem>getFieldValue(brBasicRecallItem))
                        .map(BasicRecallItem::recallItemKey)
                        .collect(Collectors.toList()));

        }

        return resultList.stream().map(x -> buildItemOutput(x, processContext)).collect(Collectors.toList());
    }

    private RecallItem buildItemOutput(SimpleDoc item, ProcessContext processContext) {
        BasicRecallItem recallItem = item.getFieldValue(brBasicRecallItem);

        RecallItem resultItem = new RecallItem();
        resultItem.setItemKey(recallItem.recallItemKey());
        resultItem.setItemId(recallItem.recallItemId());
        resultItem.setScore(recallItem.matchScore());
        resultItem.setPoolId(recallItem.poolId());
        resultItem.setWeight(0.0);
        resultItem.setRoadGroupName(recallItem.matchName());
        resultItem.setDeliverMode(getDeliverMode(recallItem));
        resultItem.setDimension(getDimension(recallItem));

        Map<String, String> reqKeys = Maps.newHashMap();
        reqKeys.put("pool_id", resultItem.getPoolId());
        if (CollectionUtils.isNotEmpty(reqKeysExtFields) && recallItem.extData() != null) {
            for (String field : reqKeysExtFields) {
                if (recallItem.extData().containsKey(field)) {
                    reqKeys.put(field, String.valueOf(recallItem.extData().get(field)));
                }
            }
        }
        resultItem.setReqKeys(reqKeys);

        Map<String, String> itemExt = Maps.newHashMap();
        resultItem.setExtInfo(itemExt);
        itemExt.put("authorId", recallItem.authorId());
        itemExt.put("sku", recallItem.subItemId());
        itemExt.put("contentId", recallItem.recallItemId());
        if (needSearchInfo) {
            itemExt.put("recallJimKey", recallItem.jimKey());
            TriggerItem triggerItem = recallItem.triggerItem();
            if (triggerItem != null) {
                itemExt.put("triggerId", triggerItem.triggerKey());
                if (triggerItem.triggerType() != null) {
                    itemExt.put("triggerType", String.valueOf(triggerItem.triggerType().getValue()));
                }
                if (triggerItem.triggerScore() != null) {
                    itemExt.put("triggerScore", String.valueOf(triggerItem.triggerScore()));
                }
                itemExt.put("triggerJimKey", triggerItem.jimKey());
            }
            if (recallItem.valueScore() != null) {
                itemExt.put("valueScore", String.valueOf(recallItem.valueScore()));
            }
        }

        if (StringUtils.isNotEmpty(copyIdToExt)) {
            itemExt.put(copyIdToExt, recallItem.recallItemId());
        }

        if (needNameList || TraceUtils.isTraceDebug()) {
            itemExt.put("matchNameList", convertObjectToString("matchNameList", recallItem.matchNameList()));
        }

        if (needKeyList || TraceUtils.isTraceDebug()) {
            itemExt.put("keyList", convertObjectToString("keyList", recallItem.keyList()));
        }

        if (needTriggerInfo && CollectionUtils.isNotEmpty(recallItem.keyList())) {
            itemExt.put("triggerKey", recallItem.keyList().get(0));
        }

        if (TraceUtils.isTraceDebug()) {
            itemExt.put("requestId", processContext.getRequest().getRequestId());
            itemExt.put("traceId", TraceUtils.getTraceId());
            itemExt.put("matchPriority", String.valueOf(recallItem.matchPriority()));
        }

        if ((TraceUtils.isTraceDebug() || outputAllExtra || CollectionUtils.isNotEmpty(outputExtraFields))
                && recallItem.extData() != null) {
            if (TraceUtils.isTraceDebug() || outputAllExtra) {
                recallItem.extData().forEach((key, value) -> {
                    String valStr = convertObjectToString(key, value);
                    if (valStr != null) {
                        itemExt.put(key, valStr);
                    }
                });
            }
            else {
                outputExtraFields.forEach(x -> {
                    String value = convertObjectToString(x, recallItem.extData().get(x));
                    if (value != null) {
                        itemExt.put(x, value);
                    }
                });
            }
        }

        // 应用字段映射
        applyFieldMapping(itemExt);

        // 应用字段复制配置
        applyCopyFieldConfig(itemExt);

        // 应用默认值配置
        applyDefaultExtraFields(itemExt);

        applyExtValueTransforms(itemExt);

        return resultItem;
    }

    private void applyFieldMapping(Map<String, String> itemExt) {
        if (MapUtils.isEmpty(fieldMapping) || MapUtils.isEmpty(itemExt)) {
            return;
        }

        fieldMapping.forEach((sourceField, targetField) -> {
            if (sourceField == null || targetField == null || sourceField.equals(targetField)) {
                return;
            }
            if (itemExt.containsKey(sourceField)) {
                String value = itemExt.get(sourceField);
                if (value != null) {
                    itemExt.put(targetField, value);
                }
                itemExt.remove(sourceField);
            }
        });
    }

    /**
     * 根据配置复制字段，保留原字段的同时写入新的字段
     */
    private void applyCopyFieldConfig(Map<String, String> itemExt) {
        if (MapUtils.isEmpty(copyFields) || MapUtils.isEmpty(itemExt)) {
            return;
        }

        copyFields.forEach((sourceField, targetField) -> {
            if (StringUtils.isEmpty(sourceField) || StringUtils.isEmpty(targetField)) {
                return;
            }
            String value = itemExt.get(sourceField);
            if (value != null) {
                itemExt.put(targetField, value);
            }
        });
    }

    /**
     * 应用默认值配置 如果字段不存在、为null或为空字符串，则使用配置的默认值
     */
    private void applyDefaultExtraFields(Map<String, String> itemExt) {
        if (MapUtils.isNotEmpty(defaultExtraFields)) {
            defaultExtraFields.forEach((fieldName, defaultValue) -> {
                String currentValue = itemExt.get(fieldName);
                if (currentValue == null || currentValue.trim().isEmpty()) {
                    itemExt.put(fieldName, defaultValue);
                }
            });
        }
    }

    private void applyExtValueTransforms(Map<String, String> itemExt) {
        if (CollectionUtils.isEmpty(extValueTransforms) || MapUtils.isEmpty(itemExt)) {
            return;
        }
        for (ExtValueTransformRule rule : extValueTransforms) {
            if (StringUtils.isEmpty(rule.field) || !itemExt.containsKey(rule.field)) {
                continue;
            }
            String value = itemExt.get(rule.field);
            if (value == null) {
                continue;
            }
            String next = applyExtValueTransform(value, rule);
            if (next != null) {
                itemExt.put(rule.field, next);
            }
        }
    }

    private static String applyExtValueTransform(String value, ExtValueTransformRule rule) {
        switch (rule.op) {
            case REPLACE:
                if (rule.param == null) {
                    return value;
                }
                return value.replace(rule.param, rule.param2 == null ? "" : rule.param2);
            case TRIM:
                return value.trim();
            case PREFIX:
                return (rule.param == null ? "" : rule.param) + value;
            case SUFFIX:
                return value + (rule.param == null ? "" : rule.param);
            default:
                return value;
        }
    }

    private static List<ExtValueTransformRule> parseExtValueTransforms(Object raw) {
        if (!(raw instanceof List)) {
            return Collections.emptyList();
        }
        List<ExtValueTransformRule> rules = new ArrayList<>();
        for (Object elem : (List<?>) raw) {
            if (!(elem instanceof Map)) {
                continue;
            }
            Map<?, ?> m = (Map<?, ?>) elem;
            Object fieldObj = m.get("field");
            Object opObj = m.get("op");
            if (!(fieldObj instanceof String) || !(opObj instanceof String)) {
                continue;
            }
            String field = ((String) fieldObj).trim();
            if (field.isEmpty()) {
                continue;
            }
            ExtValueTransformOp op = parseTransformOp((String) opObj);
            if (op == null) {
                continue;
            }
            String from = stringVal(m.get("from"));
            String to = stringVal(m.get("to"));
            String value = stringVal(m.get("value"));
            if (op == ExtValueTransformOp.REPLACE) {
                rules.add(new ExtValueTransformRule(field, op, from, to));
            }
            else if (op == ExtValueTransformOp.PREFIX || op == ExtValueTransformOp.SUFFIX) {
                rules.add(new ExtValueTransformRule(field, op, value, null));
            }
            else {
                rules.add(new ExtValueTransformRule(field, op, null, null));
            }
        }
        return rules;
    }

    private static ExtValueTransformOp parseTransformOp(String opStr) {
        if (StringUtils.isEmpty(opStr)) {
            return null;
        }
        switch (opStr.trim().toLowerCase(Locale.ROOT)) {
            case "replace":
                return ExtValueTransformOp.REPLACE;
            case "trim":
                return ExtValueTransformOp.TRIM;
            case "prefix":
                return ExtValueTransformOp.PREFIX;
            case "suffix":
                return ExtValueTransformOp.SUFFIX;
            default:
                return null;
        }
    }

    private static String stringVal(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private String convertObjectToString(String key, Object value) {
        try {
            FormatConfig config = MapUtils.isNotEmpty(outputFormatConfig) ? outputFormatConfig.get(key) : null;
            if (config != null) {
                return config.format.convert(value, config.param);
            }
            if (value != null) {
                if (value instanceof String) {
                    return (String) value;
                }
                else if (value instanceof Map) {
                    return ObjectMapperUtils.mapper.writeValueAsString(value);
                }
                else if (value instanceof Collection || value.getClass().isArray()) {
                    return ObjectMapperUtils.mapper.writeValueAsString(value);
                }
                else {
                    return value.toString();
                }
            }
        }
        catch (JsonProcessingException e) {
            LogUtil.error("failed write field:{}", key, e);
        }
        return null;
    }

    private String getDimension(BasicRecallItem item) {
        if (item.getFieldValue(brDimension) != null) {
            return String.valueOf(item.getFieldValue(brDimension));
        }
        return Opt16.ofNullable(Type.getValue(item.type())).map(Enum::name).orElse("unknown");
    }

    private int getDeliverMode(BasicRecallItem item) {
        Object obj = item.extData().get(RowUtils.DELIVER_MODE);
        if (obj instanceof Integer) {
            return (Integer) obj;
        }
        else if (obj instanceof String) {
            return NumberUtils.parseNumber((String) obj, Integer.class);
        }
        return 0;
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.ADAPTOR;
    }

    private Map<String, FormatConfig> parseOutputConfig(Object config) {
        if (!(config instanceof Map)) {
            return Collections.emptyMap();
        }
        Map<String, FormatConfig> parsed = Maps.newHashMap();
        ((Map<?, ?>) config).forEach((key, value) -> {
            if (key instanceof String && value instanceof String) {
                String valueStr = (String) value;
                OutputValueFormat format = null;
                String param = null;

                // 检查是否是 enum:类型名 格式
                if (valueStr.startsWith("enum:")) {
                    param = valueStr.substring(5).trim();
                    format = OutputValueFormat.ENUM;
                }
                else {
                    // 普通格式转换
                    format = OutputValueFormat.from(valueStr);
                }

                if (format != null) {
                    parsed.put((String) key, new FormatConfig(format, param));
                }
            }
        });
        return parsed;
    }

}
