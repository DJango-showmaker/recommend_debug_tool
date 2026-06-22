package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.lang.Opt;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.google.protobuf.ByteString;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BehaviorUserFeatureInvoker;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RequestUtils;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.core.model.util.FieldNameEnumUtils;
import com.jd.gie.framework.common.cache.CacheTypeEnum;
import com.jd.gie.framework.common.cache.KeyPair;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.content.recall.basic.operator.utils.RecallParamUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.common.CommonMethods;
import com.jd.uads.common.sequence.MapDataTable;
import com.jd.uads.common.sequence.Schema;
import com.jd.uads.common.sequence.util.SchemaUtil;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Data
public class UserVideoBehaviorsFetchProcessor extends TriggerFetchProcessor {

    private static final String BEHAVIOR_EMIT_NAME = "user_video_behavior_trigger";

    private static final String BEHAVIOR_LIMIT_CONFIG_KEY = "behaviorLimit";

    private static final String BEHAVIOR_COUNT_CONFIG_KEY = "behaviorCount";

    private static final String BEHAVIOR_COUNT_REQUEST_KEY = "vid_trigger_num";

    private static final String BEHAVIOR_TRIGGER_SCORE_CONFIG_KEY = "behaviorTriggerScore";

    private static final String BEHAVIOR_DELIMITER = ",";

    private static final String USER_CLICK_VIDEO_SEQ_FEATURE = "user_click_video_seq";

    private Map<FieldNameEnum, String> featureNameMapping;

    private static final Schema videoFeatureSchema = SchemaUtil.buildSchema(
            "[{\"number\":2,\"name\":\"videoId\",\"fieldType\":\"Long\",\"nullable\":false,\"codecType\":\"Dict\"}]");

    private static final Schema clickFeatureSchema = SchemaUtil.buildSchema(
            "[{\"number\":2,\"name\":\"videoId\",\"fieldType\":\"Long\",\"nullable\":false,\"codecType\":\"Dict\"},{\"number\":4,\"name\":\"videoPlayTime\",\"fieldType\":\"Long\",\"nullable\":false,\"codecType\":\"Dict\"},{\"number\":5,\"name\":\"videoDuration\",\"fieldType\":\"Long\",\"nullable\":false,\"codecType\":\"Dict\"}]");

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        return true;
    }

    @Override
    protected CommonRecallConfig doInitProcessorConfig(Map<String, Object> processorConfig,
            CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        initializeBehaviorConfiguration(processorConfig);
        return recallConfig;
    }

    @Override
    public int doProcess() {
        try {
            ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);
            Integer behaviorCount = RecallParamUtils.getParamBehaviorCount(processContext, getRecallConfig());

            // 提前获取 limitMap，用于确定要处理的特征列表
            Map<String, Integer> limitMap = RecallParamUtils.getParamBehaviorLimit(processContext, getRecallConfig());

            List<TriggerItem> triggerItems = processBehaviorTriggers(processContext, limitMap);
            return emitTriggerItems(triggerItems, behaviorCount);
        }
        catch (Exception e) {
            LogUtil.error("Failed to process user video behaviors", e);
            return -1;
        }
    }

    /**
     * 初始化行为配置
     */
    private void initializeBehaviorConfiguration(Map<String, Object> processorConfig) {
        getRecallConfig().setBehaviorLimit((Map<String, Integer>) processorConfig.get(BEHAVIOR_LIMIT_CONFIG_KEY));
        getRecallConfig().setBehaviorLimitParamName((String) processorConfig.get("behaviorLimitParamName"));

        String count = (String) processorConfig.get(BEHAVIOR_COUNT_CONFIG_KEY);
        getRecallConfig().setBehaviorCount(Objects.nonNull(count) ? Integer.parseInt(count) : null);
        getRecallConfig().setBehaviorCountParamName((String) processorConfig.get("behaviorCountParamName"));
        getRecallConfig().setPlayTimeLimitParamName((String) processorConfig.get("playTimeLimitParamName"));
        getRecallConfig().setBehaviorSeq((List<String>) processorConfig.get("behaviorSeq"));

        Map<String, BigDecimal> behaviorTriggerScoreConfig = (Map<String, BigDecimal>) processorConfig
            .get(BEHAVIOR_TRIGGER_SCORE_CONFIG_KEY);
        getRecallConfig().setBehaviorTriggerScore(convertBehaviorTriggerScores(behaviorTriggerScoreConfig));
    }

    private Map<String, Double> convertBehaviorTriggerScores(Map<String, BigDecimal> behaviorTriggerScoreConfig) {
        if (behaviorTriggerScoreConfig == null) {
            return Collections.emptyMap();
        }

        return behaviorTriggerScoreConfig.entrySet()
            .stream()
            .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().doubleValue()));
    }

    private List<TriggerItem> processBehaviorTriggers(ProcessContext processContext, Map<String, Integer> limitMap) {
        List<FieldNameEnum> requiredFeatures = extractRequiredFeatures(limitMap);
        Map<FieldNameEnum, Object> userFeatureMap = fetchUserFeatures(processContext, requiredFeatures);

        return convertFeaturesToTriggerItems(userFeatureMap, processContext, limitMap);
    }

    /**
     * 提取所需的特征枚举
     */
    private List<FieldNameEnum> extractRequiredFeatures(Map<String, Integer> limitMap) {
        featureNameMapping = new HashMap<>();
        List<FieldNameEnum> features = new ArrayList<>();

        // 从 limitMap 的 keySet 获取特征列表
        Set<String> featureNames = limitMap != null ? limitMap.keySet() : Collections.emptySet();

        for (String featureName : featureNames) {
            if (!StringUtils.hasText(featureName)) {
                continue;
            }
            try {
                FieldNameEnum fieldEnum = FieldNameEnumUtils.getFieldName(featureName);
                if (fieldEnum != null) {
                    features.add(fieldEnum);
                    featureNameMapping.put(fieldEnum, featureName);
                }
                else {
                    LogUtil.error("Feature name not found: {}", featureName);
                }
            }
            catch (Exception e) {
                LogUtil.error("Failed to get FieldNameEnum for feature: {}", featureName, e);
            }
        }

        return features;
    }

    /**
     * 获取用户特征数据
     */
    private Map<FieldNameEnum, Object> fetchUserFeatures(ProcessContext processContext,
            List<FieldNameEnum> requiredFeatures) {
        String userPin = processContext.getRequest().getPin();

        if (!StringUtils.hasText(userPin)) {
            LogUtil.warn("User pin is empty, returning empty feature map");
            return Collections.emptyMap();
        }

        BehaviorUserFeatureInvoker featureInvoker = createFeatureInvoker(processContext, requiredFeatures);

        return invokeUserFeaturesWithCache(featureInvoker, userPin, requiredFeatures);
    }

    private BehaviorUserFeatureInvoker createFeatureInvoker(ProcessContext processContext,
            List<FieldNameEnum> requiredFeatures) {
        BehaviorUserFeatureInvoker invoker = new BehaviorUserFeatureInvoker(
                getRecallConfig().getDataSource(processContext));
        invoker.setFeatures(requiredFeatures);
        invoker.setPin(processContext.getRequest().getPin());
        invoker.setBizId(processContext.getRequest().getBizId());
        return invoker;
    }

    /**
     * 调用用户特征服务（支持缓存）
     */
    private Map<FieldNameEnum, Object> invokeUserFeaturesWithCache(BehaviorUserFeatureInvoker featureInvoker,
            String userPin, List<FieldNameEnum> requiredFeatures) {
        return Opt.ofNullable(userPin)
            .filter(StringUtils::hasText)
            .map(pin -> getRecallConfig().getCache()
                    ? CommonMethods.addFeaturesWithCache(featureInvoker,
                            Lists.newArrayList(KeyPair.from(pin, requiredFeatures)), CacheTypeEnum.USER_FEATURE)
                    : featureInvoker.doInvoke().orElse(Maps.newHashMap()))
            .filter(featureMap -> !CollectionUtils.isEmpty(featureMap))
            .map(featureMap -> featureMap.getOrDefault(userPin, Collections.emptyMap()))
            .orElse(Collections.emptyMap());
    }

    /**
     * 将特征数据转换为trigger item
     */
    private List<TriggerItem> convertFeaturesToTriggerItems(Map<FieldNameEnum, Object> userFeatureMap,
            ProcessContext processContext, Map<String, Integer> limitMap) {
        Set<String> seenTriggerKeys = new HashSet<>();
        List<TriggerItem> allTriggerItems = new ArrayList<>();

        Map<FieldNameEnum, Object> sortedFeatureMap = sortFeaturesByBehaviorSeq(userFeatureMap);

        for (Map.Entry<FieldNameEnum, Object> featureEntry : sortedFeatureMap.entrySet()) {
            String featureName = featureNameMapping.get(featureEntry.getKey());
            int behaviorLimit = limitMap != null && featureName != null
                    ? (limitMap.get(featureName) != null ? limitMap.get(featureName) : Integer.MAX_VALUE)
                    : Integer.MAX_VALUE;

            List<TriggerItem> behaviorTriggerItems = processSingleBehaviorFeature(featureEntry, processContext,
                    behaviorLimit);

            for (TriggerItem triggerItem : behaviorTriggerItems) {
                String triggerKey = triggerItem.triggerKey();
                if (triggerKey != null && seenTriggerKeys.add(triggerKey)) {
                    allTriggerItems.add(triggerItem);
                }
            }
        }

        return allTriggerItems;
    }

    /**
     * 根据 behaviorSeq 配置对特征进行排序 如果 behaviorSeq 为空，返回原 Map；否则按列表顺序排序，剩余特征放在最后
     */
    private Map<FieldNameEnum, Object> sortFeaturesByBehaviorSeq(Map<FieldNameEnum, Object> userFeatureMap) {
        List<String> behaviorSeq = getRecallConfig().getBehaviorSeq();
        if (CollectionUtils.isEmpty(behaviorSeq)) {
            return userFeatureMap;
        }

        Map<String, FieldNameEnum> nameToEnumMap = new HashMap<>();
        featureNameMapping.forEach((k, v) -> nameToEnumMap.put(v, k));

        Map<FieldNameEnum, Object> sortedMap = new LinkedHashMap<>();
        Set<FieldNameEnum> processedEnums = new HashSet<>();

        behaviorSeq.forEach(featureName -> {
            FieldNameEnum fieldEnum = nameToEnumMap.get(featureName);
            if (fieldEnum != null && userFeatureMap.containsKey(fieldEnum)) {
                sortedMap.put(fieldEnum, userFeatureMap.get(fieldEnum));
                processedEnums.add(fieldEnum);
            }
        });

        userFeatureMap.forEach((k, v) -> {
            if (!processedEnums.contains(k)) {
                sortedMap.put(k, v);
            }
        });

        return sortedMap;
    }

    /**
     * 处理单个行为特征
     */
    private List<TriggerItem> processSingleBehaviorFeature(Map.Entry<FieldNameEnum, Object> featureEntry,
            ProcessContext processContext, int behaviorLimit) {
        FieldNameEnum featureKey = featureEntry.getKey();
        String featureName = featureNameMapping.get(featureKey);

        if (featureName == null) {
            LogUtil.warn("Unknown feature mapping for key: {}", featureKey);
            return Collections.emptyList();
        }

        Double triggerScore = getRecallConfig().getBehaviorTriggerScore().get(featureName);

        try {
            // 根据特征类型选择 schema
            boolean isClickFeature = USER_CLICK_VIDEO_SEQ_FEATURE.equals(featureName);
            Schema schema = isClickFeature ? clickFeatureSchema : videoFeatureSchema;

            // 解析数据
            MapDataTable maps = MapDataTable.parseFrom(schema, ((ByteString) featureEntry.getValue()).toByteArray());
            int beforeFilterCount = maps.size();

            // 提取 videoId，如果是 click 特征且配置了 playTime 限制则进行过滤
            Long playTimeLimit = isClickFeature ? parsePlayTimeLimit(processContext) : null;
            List<Long> behaviorValues = extractVideoIds(maps, playTimeLimit, behaviorLimit);
            int afterFilterCount = behaviorValues.size();

            LogUtil.info("Feature: {}, before filter: {}, after filter: {}", featureName, beforeFilterCount,
                    afterFilterCount);

            return createTriggerItemsFromBehaviorValues(featureName, triggerScore, behaviorValues);
        }
        catch (Exception e) {
            LogUtil.error("Failed to process feature: {}", featureName, e);
            return Collections.emptyList();
        }
    }

    /**
     * 从 MapDataTable 中提取 videoId 列表
     * @param maps 数据表
     * @param playTimeLimit playTime 限制值，为 null 时不过滤
     * @param behaviorLimit 数量限制
     * @return videoId 列表
     */
    private List<Long> extractVideoIds(MapDataTable maps, Long playTimeLimit, int behaviorLimit) {
        return maps.stream()
            .filter(e -> playTimeLimit == null || filterByplayTime(e, playTimeLimit))
            .map(e -> (Long) e.get("videoId"))
            .distinct()
            .limit(behaviorLimit)
            .collect(Collectors.toList());
    }

    /**
     * 根据 playTime 过滤记录
     */
    private boolean filterByplayTime(Map<String, Object> record, Long playTimeLimit) {
        Object playTimeObj = record.get("videoPlayTime");
        if (playTimeObj == null) {
            return false;
        }
        long playTime = playTimeObj instanceof Long ? (Long) playTimeObj : Long.parseLong(playTimeObj.toString());
        return playTime >= playTimeLimit;
    }

    /**
     * 解析 playTime 限制值
     */
    private Long parsePlayTimeLimit(ProcessContext processContext) {
        if (!StringUtils.hasText(getRecallConfig().getPlayTimeLimitParamName())) {
            return null;
        }
        String playTimeLimit = null;
        Opt16<Object> processContextValue = RequestUtils.getProcessContextValue(processContext,
                getRecallConfig().getPlayTimeLimitParamName());
        if (processContextValue.isPresent()) {
            playTimeLimit = (String) processContextValue.get();
        }

        if (!StringUtils.hasText(playTimeLimit)) {
            return null;
        }

        try {
            return Long.parseLong(playTimeLimit.trim());
        }
        catch (NumberFormatException e) {
            LogUtil.error("Failed to parse clickPlayTimeLimit: {}", playTimeLimit, e);
            return null;
        }
    }

    /**
     * 从行为值创建trigger
     */
    private List<TriggerItem> createTriggerItemsFromBehaviorValues(String featureName, Double triggerScore,
            List<Long> behaviorValues) {
        if (behaviorValues == null) {
            return Collections.emptyList();
        }

        List<TriggerItem> triggerItems = new ArrayList<>();

        for (Long behaviorValue : behaviorValues) {
            if (behaviorValue == null) {
                continue;
            }

            TriggerItem triggerItem = createTriggerItem(featureName, triggerScore, behaviorValue);
            triggerItems.add(triggerItem);
        }

        return triggerItems;
    }

    /**
     * 检查是否达到限制数量
     */
    private boolean isLimitReached(Integer behaviorLimit, int processedCount) {
        return behaviorLimit != null && behaviorLimit > 0 && processedCount >= behaviorLimit;
    }

    /**
     * 创建trigger item
     */
    private TriggerItem createTriggerItem(String behaviorType, Double triggerScore, Long behaviorValue) {
        TriggerItem triggerItem = new TriggerItem();
        triggerItem.triggerKey(behaviorValue.toString());
        triggerItem.triggerName(behaviorType);
        triggerItem.triggerScore(triggerScore);
        return triggerItem;
    }

    /**
     * 发送trigger item
     */
    private int emitTriggerItems(List<TriggerItem> triggerItems, Integer behaviorCount) {
        LogUtil.info("{} trigger {} count: {}", vertex.toString(), BEHAVIOR_EMIT_NAME, triggerItems.size());

        if (Objects.nonNull(behaviorCount) && behaviorCount < triggerItems.size()) {
            triggerItems = triggerItems.subList(0, behaviorCount);
        }

        MaterialItems materialItems = MaterialItems.fromTriggerItems(triggerItems);
        int emitResult = emitOutputData(materialItems, 0, MaterialItems.class, materialItems.getOutputCount());

        if (emitResult != 0) {
            LogUtil.error("Failed to emit trigger items: {}", triggerItems);
        }

        return emitResult;
    }

}
