package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.data.ItemFeatureListConfig;
import com.jd.gie.content.recall.basic.model.data.SingleFeatureConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.CommonUADSItemAttrV2Invoker;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerType;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 视频特征获取处理器
 * <p>
 * 从输入的视频数据中提取视频ID，调用UADS服务获取视频特征数据， 并将特征数据转换为TriggerItem列表，按特征名称分别输出到对应的输出节点。
 * </p>
 *
 * @author system
 */
@Data
@Slf4j
public class VideoFeatureFetchProcessor extends CommonUADSItemAttrProcessor {

    private static final String OUTPUT_FORMAT = "video_trigger_%s";

    private static final double DEFAULT_TRIGGER_SCORE = 1.0;

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(MaterialItems.class);
        for (int i = 0; i < vertex.getAnonymousEmitSize(); i++) {
            vertex.getNamedEmit(i).declareType(MaterialItems.class);
        }
        return true;
    }

    /**
     * 主处理流程
     * <p>
     * 1. 从输入数据中提取视频ID列表 2. 验证输入和配置的有效性 3. 调用UADS服务获取视频特征数据 4. 将特征数据转换为TriggerItem列表 5.
     * 为每个特征配置发送输出数据到对应的输出节点
     * </p>
     * @return 处理结果码，0表示成功
     */
    @Override
    public int doProcess() {
        MaterialItems items = vertex.getAnonymousDependency(0).getTarget().getValue();
        if (items == null || CollectionUtils.isEmpty(items.data())) {
            LogUtil.info("input is empty");
            return 0;
        }

        List<Long> videoIds = extractVideoIds(items.data());
        if (!validateInput(videoIds)) {
            return 0;
        }

        ItemFeatureListConfig contentItemFeature = getRecallConfig().getUadsItemAttrConfig().getContentItemFeature();
        Opt16<Map<Long, Map<String, Object>>> videoFeatureOpt = fetchVideoFeatures(videoIds, contentItemFeature);
        Map<String, List<TriggerItem>> triggerListMap = transToTriggerItems(videoFeatureOpt);

        Map<String, Integer> outputNameToIndex = buildOutputNameToIndexMap();
        emitFeatureOutputs(contentItemFeature.getFeatureList(), triggerListMap, outputNameToIndex);

        return 0;
    }

    /**
     * 从SimpleDoc列表中提取视频ID
     * <p>
     * 从每个SimpleDoc中获取TriggerItem，提取其triggerKey并转换为Long类型的视频ID。 过滤掉null值并去重。
     * </p>
     * @param data SimpleDoc列表
     * @return 去重后的视频ID列表
     */
    private List<Long> extractVideoIds(List<SimpleDoc> data) {
        return data.stream().map(this::getVideoId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
    }

    /**
     * 验证输入数据和配置的有效性
     * @param videoIds 视频ID列表
     * @return true表示验证通过，false表示验证失败
     */
    private boolean validateInput(List<Long> videoIds) {
        ItemFeatureListConfig contentItemFeature = getRecallConfig().getUadsItemAttrConfig().getContentItemFeature();
        return !CollectionUtils.isEmpty(videoIds) && contentItemFeature != null
                && !CollectionUtils.isEmpty(contentItemFeature.getFeatureList());
    }

    /**
     * 创建UADS调用器并获取视频特征数据
     * @param videoIds 视频ID列表
     * @param contentItemFeature 特征配置
     * @return 视频特征数据的Optional包装，key为视频ID，value为特征名称到特征值的映射
     */
    private Opt16<Map<Long, Map<String, Object>>> fetchVideoFeatures(List<Long> videoIds,
            ItemFeatureListConfig contentItemFeature) {
        CommonUADSItemAttrV2Invoker invoker = new CommonUADSItemAttrV2Invoker(getRecallConfig().getDataSource());
        invoker.setItemFeatureListConfig(contentItemFeature);
        invoker.setUseUADSNewSdk(true);
        invoker.setItemIds(videoIds);
        invoker.setRecallConfig(getRecallConfig());
        invoker.buildParam();
        return invoker.doInvoke();
    }

    /**
     * 构建输出名称到输出索引的映射
     * <p>
     * 遍历所有输出节点，建立输出节点名称到其索引的映射关系， 用于后续根据特征名称找到对应的输出节点。
     * </p>
     * @return 输出名称到索引的映射
     */
    private Map<String, Integer> buildOutputNameToIndexMap() {
        Map<String, Integer> outputNameToIndex = new HashMap<>();
        for (int i = 0; i < vertex.getAnonymousEmitSize(); i++) {
            String outputName = vertex.getNamedEmit(i).getName();
            outputNameToIndex.put(outputName, i);
        }
        return outputNameToIndex;
    }

    /**
     * 为每个特征配置发送输出数据到对应的输出节点
     * <p>
     * 遍历特征配置列表，根据特征名称查找对应的TriggerItem列表， 将TriggerItem列表转换为MaterialItems并发送到对应的输出节点。
     * 如果找不到对应的输出节点，则记录警告日志。
     * </p>
     * @param featureList 特征配置列表
     * @param triggerListMap 特征名称到TriggerItem列表的映射
     * @param outputNameToIndex 输出名称到索引的映射
     */
    private void emitFeatureOutputs(List<SingleFeatureConfig> featureList,
            Map<String, List<TriggerItem>> triggerListMap, Map<String, Integer> outputNameToIndex) {
        for (SingleFeatureConfig featureConfig : featureList) {
            String featureName = featureConfig.getFeatureName();
            String expectedOutputName = String.format(OUTPUT_FORMAT, featureName);
            List<TriggerItem> triggerItems = triggerListMap.getOrDefault(featureName, new ArrayList<>());

            Integer outputIndex = outputNameToIndex.get(expectedOutputName);
            if (outputIndex != null) {
                MaterialItems emitItem = MaterialItems.fromTriggerItems(triggerItems);
                int emitResult = emitOutputData(emitItem, outputIndex, MaterialItems.class, emitItem.getOutputCount());
                if (emitResult != 0) {
                    LogUtil.error("emit {} failed", expectedOutputName);
                }
                else {
                    LogUtil.info("emit {} success, count: {}", expectedOutputName, emitItem.getOutputCount());
                }
            }
            else {
                LogUtil.warn("output node {} not found for feature {}", expectedOutputName, featureName);
            }
        }
    }

    /**
     * 将视频特征数据转换为按特征名称分组的TriggerItem列表
     * <p>
     * 遍历视频特征数据，为每个视频的每个特征值创建对应的TriggerItem。
     * 根据特征名称查找对应的TriggerType，并根据特征值的类型（字符串、集合、数组、数字等） 进行相应的处理，生成TriggerItem列表。
     * </p>
     * @param videoFeatureOpt 视频特征数据的Optional包装
     * @return 特征名称到TriggerItem列表的映射
     */
    private Map<String, List<TriggerItem>> transToTriggerItems(Opt16<Map<Long, Map<String, Object>>> videoFeatureOpt) {
        Map<String, List<TriggerItem>> result = new HashMap<>();
        if (!videoFeatureOpt.isPresent()) {
            return result;
        }

        Map<Long, Map<String, Object>> featureData = videoFeatureOpt.get();
        for (Map.Entry<Long, Map<String, Object>> videoEntry : featureData.entrySet()) {
            Long videoId = videoEntry.getKey();
            Map<String, Object> features = videoEntry.getValue();
            if (features == null || features.isEmpty()) {
                continue;
            }

            String jimKey = String.valueOf(videoId);
            for (Map.Entry<String, Object> featureEntry : features.entrySet()) {
                String featureName = featureEntry.getKey();
                Object featureValue = featureEntry.getValue();
                if (featureValue == null) {
                    continue;
                }

                TriggerType triggerType = TriggerType.getByTriggerName(featureName);
                if (triggerType == null) {
                    LogUtil.warn("TriggerType not found for feature name: {}", featureName);
                    continue;
                }

                List<TriggerItem> triggerList = result.computeIfAbsent(featureName, k -> new ArrayList<>());
                processFeatureValue(featureValue, jimKey, triggerType, triggerList);
            }
        }

        return result;
    }

    /**
     * 根据特征值的类型处理并创建TriggerItem
     * <p>
     * 支持以下类型的特征值：
     * <ul>
     * <li>字符串类型：按逗号分隔，每个非空非"0"的部分生成一个TriggerItem</li>
     * <li>可迭代类型（List等）：每个非空非"0"的元素生成一个TriggerItem</li>
     * <li>数组类型：每个非空非"0"的元素生成一个TriggerItem</li>
     * <li>数字类型：如果非0，生成一个TriggerItem</li>
     * </ul>
     * 其他类型将被忽略。
     * </p>
     * @param value 特征值
     * @param jimKey JIM键（视频ID的字符串形式）
     * @param triggerType 触发类型
     * @param triggerList 要添加TriggerItem的列表
     */
    private void processFeatureValue(Object value, String jimKey, TriggerType triggerType,
            List<TriggerItem> triggerList) {
        if (value == null) {
            return;
        }

        if (value instanceof String) {
            processStringValue((String) value, jimKey, triggerType, triggerList);
        }
        else if (value instanceof Iterable) {
            processIterableValue((Iterable<?>) value, jimKey, triggerType, triggerList);
        }
        else if (value.getClass().isArray()) {
            processArrayValue(value, jimKey, triggerType, triggerList);
        }
        else if (value instanceof Number) {
            processNumberValue((Number) value, jimKey, triggerType, triggerList);
        }
    }

    /**
     * 处理字符串类型的特征值
     * <p>
     * 按逗号分隔字符串，每个非空且非"0"的部分生成一个TriggerItem。
     * </p>
     * @param strValue 字符串特征值
     * @param jimKey JIM键
     * @param triggerType 触发类型
     * @param triggerList 要添加TriggerItem的列表
     */
    private void processStringValue(String strValue, String jimKey, TriggerType triggerType,
            List<TriggerItem> triggerList) {
        String trimmed = strValue.trim();
        if (trimmed.isEmpty() || "0".equals(trimmed)) {
            return;
        }

        String[] parts = trimmed.split(",");
        for (String part : parts) {
            String partTrimmed = part.trim();
            if (!partTrimmed.isEmpty() && !"0".equals(partTrimmed)) {
                triggerList.add(createTriggerItem(jimKey, partTrimmed, triggerType));
            }
        }
    }

    /**
     * 处理可迭代类型的特征值
     * <p>
     * 遍历可迭代对象，每个非空且非"0"的元素生成一个TriggerItem。
     * </p>
     * @param iterable 可迭代对象
     * @param jimKey JIM键
     * @param triggerType 触发类型
     * @param triggerList 要添加TriggerItem的列表
     */
    private void processIterableValue(Iterable<?> iterable, String jimKey, TriggerType triggerType,
            List<TriggerItem> triggerList) {
        for (Object element : iterable) {
            if (shouldSkipValue(element)) {
                continue;
            }
            triggerList.add(createTriggerItem(jimKey, String.valueOf(element), triggerType));
        }
    }

    /**
     * 处理数组类型的特征值
     * <p>
     * 遍历数组，每个非空且非"0"的元素生成一个TriggerItem。
     * </p>
     * @param array 数组对象
     * @param jimKey JIM键
     * @param triggerType 触发类型
     * @param triggerList 要添加TriggerItem的列表
     */
    private void processArrayValue(Object array, String jimKey, TriggerType triggerType,
            List<TriggerItem> triggerList) {
        int length = java.lang.reflect.Array.getLength(array);
        for (int i = 0; i < length; i++) {
            Object element = java.lang.reflect.Array.get(array, i);
            if (shouldSkipValue(element)) {
                continue;
            }
            triggerList.add(createTriggerItem(jimKey, String.valueOf(element), triggerType));
        }
    }

    /**
     * 处理数字类型的特征值
     * <p>
     * 如果数字非0，生成一个TriggerItem。
     * </p>
     * @param number 数字特征值
     * @param jimKey JIM键
     * @param triggerType 触发类型
     * @param triggerList 要添加TriggerItem的列表
     */
    private void processNumberValue(Number number, String jimKey, TriggerType triggerType,
            List<TriggerItem> triggerList) {
        if (shouldSkipValue(number)) {
            return;
        }
        triggerList.add(createTriggerItem(jimKey, String.valueOf(number), triggerType));
    }

    /**
     * 创建TriggerItem对象
     * <p>
     * 使用提供的参数创建并配置TriggerItem，设置默认的triggerScore为1.0。
     * </p>
     * @param jimKey JIM键（视频ID的字符串形式）
     * @param triggerKey 触发键（特征值的字符串形式）
     * @param triggerType 触发类型
     * @return 配置好的TriggerItem对象
     */
    private TriggerItem createTriggerItem(String jimKey, String triggerKey, TriggerType triggerType) {
        return new TriggerItem().jimKey(jimKey)
            .triggerKey(triggerKey)
            .triggerType(triggerType)
            .triggerScore(DEFAULT_TRIGGER_SCORE);
    }

    /**
     * 判断是否应该跳过该值
     * <p>
     * 跳过以下情况的值：
     * <ul>
     * <li>null值</li>
     * <li>数字类型的0值</li>
     * <li>字符串类型的"0"值（去除空白后）</li>
     * </ul>
     * </p>
     * @param value 要判断的值
     * @return true表示应该跳过，false表示不应该跳过
     */
    private boolean shouldSkipValue(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof Number) {
            Number num = (Number) value;
            return num.doubleValue() == 0.0;
        }
        if (value instanceof String) {
            String str = (String) value;
            return "0".equals(str.trim());
        }
        return false;
    }

    protected Long getVideoId(SimpleDoc input) {
        if (input == null) {
            return null;
        }
        TriggerItem item = input.getFieldValue(BasicRecallFieldNameEnums.brTriggerItem);
        if (item == null || item.triggerKey() == null) {
            return null;
        }
        try {
            return Long.valueOf(item.triggerKey());
        }
        catch (NumberFormatException e) {
            LogUtil.warn("Failed to parse videoId from triggerKey: {}", item.triggerKey());
            return null;
        }
    }

}