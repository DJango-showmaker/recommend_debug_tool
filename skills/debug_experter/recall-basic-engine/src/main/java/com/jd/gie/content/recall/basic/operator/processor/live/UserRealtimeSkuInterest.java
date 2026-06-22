package com.jd.gie.content.recall.basic.operator.processor.live;

import cn.hutool.core.lang.Opt;
import com.google.common.collect.ImmutableBiMap;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.jd.datacenter.model.proto.user.UserInfoProto;
import com.jd.fastjson.JSON;
import com.jd.gie.content.recall.basic.model.data.FilterOperationConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.processor.TriggerFetchProcessor;
import com.jd.gie.content.recall.basic.operator.processor.UserBehaviorsFetchProcessor;
import com.jd.gie.content.recall.basic.operator.third.BehaviorUserFeatureInvoker;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RecallParamUtils;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.core.model.util.FieldNameEnumUtils;
import com.jd.gie.framework.common.cache.CacheTypeEnum;
import com.jd.gie.framework.common.cache.KeyPair;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.infrastructure.common.CommonMethods;
import com.jd.ninen.enums.UserBeahviorEnum;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import cn.hutool.core.lang.Pair;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Data
public class UserRealtimeSkuInterest extends TriggerFetchProcessor {

    public static final Map<String, String> USER_SKU_BEHAVIOUR_ENUM_MAP = new HashMap<String, String>() {
        {
            put(UserBeahviorEnum.CLICK.getBehavior(), "UserBehaviorInfo.user_click_sku");
            put(UserBeahviorEnum.BROWSE.getBehavior(), "UserBehaviorInfo.user_browse_sku");
            put(UserBeahviorEnum.ORDER.getBehavior(), "UserBehaviorInfo.user_order_sku");
            put(UserBeahviorEnum.FOLLOW.getBehavior(), "UserBehaviorInfo.user_follow_sku");
            put(UserBeahviorEnum.CART.getBehavior(), "UserBehaviorInfo.user_add_cart_sku");
        }
    };

    public static final Map<String, Integer> USER_SKU_BEHAVIOUR_NUM_MAP = new HashMap<String, Integer>() {
        {
            put(UserBeahviorEnum.CLICK.getBehavior(), 100);
            put(UserBeahviorEnum.BROWSE.getBehavior(), 100);
            put(UserBeahviorEnum.ORDER.getBehavior(), 20);
            put(UserBeahviorEnum.FOLLOW.getBehavior(), 20);
            put(UserBeahviorEnum.CART.getBehavior(), 20);
        }
    };

    public static final Map<String, Double> USER_SKU_BEHAVIOUR_WEIGHT_MAP = new HashMap<String, Double>() {
        {
            put(UserBeahviorEnum.CLICK.getBehavior(), 1.0);
            put(UserBeahviorEnum.BROWSE.getBehavior(), 1.0);
            put(UserBeahviorEnum.ORDER.getBehavior(), 2.0);
            put(UserBeahviorEnum.FOLLOW.getBehavior(), 3.0);
            put(UserBeahviorEnum.CART.getBehavior(), 5.0);
        }
    };

    public static final Integer LATEST_NUM = 10;

    public static final Integer RECENT_NUM = 30;

    public static final Integer ALL_NUM = 60;

    public static final Integer LATEST_PRIORITY = 10;

    public static final Integer RECENT_PRIORITY = 8;

    public static final Integer OTHER_PRIORITY = 5;

    private UserBehaviorsFetchProcessor.UserBehaviorsFilterConfig filterConfig;

    @Override
    protected CommonRecallConfig doInitProcessorConfig(Map<String, Object> processorConfig,
            CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        String behaviors = (String) processorConfig.getOrDefault("behaviors", "");
        recallConfig.setBehaviorList(Arrays.asList(behaviors.split(",")));
        if (processorConfig.containsKey("behaviorLimit")) {
            recallConfig.setBehaviorLimit((Map<String, Integer>) processorConfig.get("behaviorLimit"));
        }
        if (processorConfig.containsKey("behaviorTriggerScore")) {
            recallConfig.setBehaviorTriggerScore(
                    ((Map<String, BigDecimal>) processorConfig.get("behaviorTriggerScore")).entrySet()
                        .stream()
                        .collect(Collectors.toMap(Map.Entry::getKey, x -> x.getValue().doubleValue())));
        }
        if (processorConfig.containsKey("behaviorFilterConfig")) {
            filterConfig = JSON.parseObject(JSON.toJSONString(processorConfig.get("behaviorFilterConfig")),
                    UserBehaviorsFetchProcessor.UserBehaviorsFilterConfig.class);
        }
        if (processorConfig.containsKey("multiPriority")) {
            recallConfig.setMultiPriority((Map<String, Integer>) processorConfig.get("multiPriority"));
        }
        recallConfig.setMatchPriority((Integer) processorConfig.getOrDefault("priority", 0));
        recallConfig.setMatchName((String) processorConfig.getOrDefault("matchName", ""));
        return recallConfig;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);
        // 用户行为类型
        List<FieldNameEnum> behavEnums = USER_SKU_BEHAVIOUR_ENUM_MAP.values()
            .stream()
            .map(FieldNameEnumUtils::getFieldName)
            .collect(Collectors.toList());
        List<String> behavList = new ArrayList<>(USER_SKU_BEHAVIOUR_ENUM_MAP.keySet());
        if (!getRecallConfig().getBehaviorList().isEmpty()) {
            behavEnums = getRecallConfig().getBehaviorList().stream().map(x -> {
                if (USER_SKU_BEHAVIOUR_ENUM_MAP.containsKey(x)) {
                    return FieldNameEnumUtils.getFieldName(USER_SKU_BEHAVIOUR_ENUM_MAP.get(x));
                }
                else {
                    return null;
                }
            }).filter(Objects::nonNull).collect(Collectors.toList());
            behavList = getRecallConfig().getBehaviorList();
        }
        // 用户行为数量上限
        Map<FieldNameEnum, Integer> behavLimitMap = USER_SKU_BEHAVIOUR_NUM_MAP.entrySet()
            .stream()
            .collect(Collectors.toMap(x -> FieldNameEnumUtils.getFieldName(USER_SKU_BEHAVIOUR_ENUM_MAP.get(x.getKey())),
                    Map.Entry::getValue));
        Map<String, Integer> limitMap = RecallParamUtils.getParamBehaviorLimit(processContext, getRecallConfig());
        if (!limitMap.isEmpty()) {
            behavLimitMap = limitMap.entrySet()
                .stream()
                .filter(x -> USER_SKU_BEHAVIOUR_ENUM_MAP.containsKey(x.getKey()))
                .collect(Collectors.toMap(
                        x -> FieldNameEnumUtils.getFieldName(USER_SKU_BEHAVIOUR_ENUM_MAP.get(x.getKey())),
                        Map.Entry::getValue));
        }
        // 用户行为权重
        Map<String, Double> behavWeightMap = USER_SKU_BEHAVIOUR_WEIGHT_MAP;
        if (!getRecallConfig().getBehaviorTriggerScore().isEmpty()) {
            behavWeightMap = getRecallConfig().getBehaviorTriggerScore();
        }
        // 最终的sku数量
        int allNum = ALL_NUM;
        if (getRecallConfig().getTriggerCount() > 0) {
            allNum = getRecallConfig().getTriggerCount();
        }
        // 按时间挑选的sku数量
        int latestNum = LATEST_NUM;
        if (getRecallConfig().getMultiTriggerCount() != null
                && getRecallConfig().getMultiTriggerCount().containsKey("latest")) {
            latestNum = getRecallConfig().getMultiTriggerCount().get("latest");
        }
        int recentNum = RECENT_NUM;
        if (getRecallConfig().getMultiTriggerCount() != null
                && getRecallConfig().getMultiTriggerCount().containsKey("recent")) {
            recentNum = getRecallConfig().getMultiTriggerCount().get("recent");
        }
        // 获取不同类型的trigger的优先级
        int latestPriority = getRecallConfig().getMatchPriority();
        if (getRecallConfig().getMultiPriority() != null
                && getRecallConfig().getMultiPriority().containsKey("latest")) {
            latestPriority = getRecallConfig().getMultiPriority().get("latest");
        }
        int recentPriroty = getRecallConfig().getMatchPriority();
        if (getRecallConfig().getMultiPriority() != null
                && getRecallConfig().getMultiPriority().containsKey("recent")) {
            recentPriroty = getRecallConfig().getMultiPriority().get("recent");
        }
        int otherPriority = getRecallConfig().getMatchPriority();
        if (getRecallConfig().getMultiPriority() != null && getRecallConfig().getMultiPriority().containsKey("other")) {
            otherPriority = getRecallConfig().getMultiPriority().get("other");
        }

        String userPin = processContext.getRequest().getPin();
        BehaviorUserFeatureInvoker userFeatureInvoker = new BehaviorUserFeatureInvoker(
                getRecallConfig().getDataSource(processContext));
        userFeatureInvoker.setFeatures(behavEnums);
        userFeatureInvoker.setPin(userPin);
        userFeatureInvoker.setBizId(processContext.getRequest().getBizId());
        userFeatureInvoker.setDimensionLimitMap(behavLimitMap);

        List<FieldNameEnum> finalBehavEnums = behavEnums;
        Row userInfo = Opt.ofNullable(userPin)
            .filter(StringUtils::hasText)
            .map(pin -> getRecallConfig().getCache()
                    ? CommonMethods.addFeaturesWithCache(userFeatureInvoker,
                            Lists.newArrayList(KeyPair.from(pin, finalBehavEnums)), CacheTypeEnum.USER_FEATURE)
                    : userFeatureInvoker.doInvoke().orElse(Maps.newHashMap()))
            .filter(map -> !CollectionUtils.isEmpty(map))
            .map(map -> {
                Map.Entry<String, Map<FieldNameEnum, Object>> entry = map.entrySet().iterator().next();
                return new Row().setId(entry.getKey()).putEnumKeyMap(entry.getValue());
            })
            .orElse(new Row());

        // 解析行为
        List<TriggerItem> allItems = new ArrayList<>();
        for (String behav : behavList) {
            FieldNameEnum field = FieldNameEnumUtils.getFieldName(USER_SKU_BEHAVIOUR_ENUM_MAP.getOrDefault(behav, ""));
            List<Object> values = userInfo.getFieldValue(field);
            Integer maxNum = behavLimitMap.getOrDefault(field, 10);
            Double weight = behavWeightMap.getOrDefault(behav, 1.0);
            List<TriggerItem> items = new ArrayList<>();
            if (CollectionUtils.isEmpty(values)) {
                LogUtil.debug("{} {} behavior {} empty", vertex.getName(), userPin, field);
                continue;
            }
            if (behav.equals(UserBeahviorEnum.CLICK.getBehavior())) {
                for (Object value : values) {
                    List<UserInfoProto.UserBehaviorInfo.BehaviorDetailInfo> behaviorDetails = ((UserInfoProto.UserBehaviorInfo.UserClickSku) value)
                        .getBehaviorDetailsList();
                    if (CollectionUtils.isEmpty(behaviorDetails))
                        continue;
                    for (UserInfoProto.UserBehaviorInfo.BehaviorDetailInfo detail : behaviorDetails) {
                        long ts = detail.getTs();
                        double score = calculateBehavScore(ts, weight);
                        for (Long skuId : detail.getSkuIdList()) {
                            items.add(buildBehaviorTriggerItem(skuId, ts, score));
                        }
                    }
                }
            }
            else if (behav.equals(UserBeahviorEnum.BROWSE.getBehavior())) {
                items = values.stream().map(x -> {
                    long skuId = ((UserInfoProto.UserBehaviorInfo.UserBrowseSku) x).getSkuId();
                    long ts = ((UserInfoProto.UserBehaviorInfo.UserBrowseSku) x).getTs();
                    double score = calculateBehavScore(ts, weight);
                    return buildBehaviorTriggerItem(skuId, ts, score);
                }).collect(Collectors.toList());
            }
            else if (behav.equals(UserBeahviorEnum.ORDER.getBehavior())) {
                for (Object value : values) {
                    UserInfoProto.UserBehaviorInfo.UserOrderSku realValue = (UserInfoProto.UserBehaviorInfo.UserOrderSku) value;
                    long ts = realValue.getTs();
                    List<TriggerItem> tmpItems = realValue.getOrderSkuItemList().stream().map(x -> {
                        long skuId = x.getSkuId();
                        double score = calculateBehavScore(ts, weight);
                        return buildBehaviorTriggerItem(skuId, ts, score);
                    }).collect(Collectors.toList());
                    items.addAll(tmpItems);
                }
            }
            else if (behav.equals(UserBeahviorEnum.FOLLOW.getBehavior())) {
                items = values.stream().map(x -> {
                    long skuId = ((UserInfoProto.UserBehaviorInfo.UserFollowSku) x).getSkuId();
                    long ts = ((UserInfoProto.UserBehaviorInfo.UserFollowSku) x).getTs();
                    double score = calculateBehavScore(ts, weight);
                    return buildBehaviorTriggerItem(skuId, ts, score);
                }).collect(Collectors.toList());
            }
            else if (behav.equals(UserBeahviorEnum.CART.getBehavior())) {
                items = values.stream().map(x -> {
                    long skuId = ((UserInfoProto.UserBehaviorInfo.UserAddCartSku) x).getSkuId();
                    long ts = ((UserInfoProto.UserBehaviorInfo.UserAddCartSku) x).getTs();
                    double score = calculateBehavScore(ts, weight);
                    return buildBehaviorTriggerItem(skuId, ts, score);
                }).collect(Collectors.toList());
            }
            allItems.addAll(items.stream().limit(maxNum).collect(Collectors.toList()));
        }

        // 合并行为
        // 首先挑选时间上最近的sku
        List<TriggerItem> finalItems = new ArrayList<>();
        Set<String> skuSet = new HashSet<>();
        // 按照时间顺序，挑选最新的行为
        allItems.sort((a, b) -> Long.compare(b.timeStamp(), a.timeStamp()));
        for (TriggerItem item : allItems) {
            if (finalItems.size() >= recentNum + latestNum) {
                break;
            }
            if (!skuSet.contains(item.triggerKey())) {
                skuSet.add(item.triggerKey());
                int priority = recentPriroty;
                if (finalItems.size() < latestNum) {
                    priority = latestPriority;
                }
                item.setFieldValue("priority", priority);
                item.setFieldValue("triggerScore", item.triggerScore());
                finalItems.add(item);
            }
        }
        // 按照每个sku的累计分数，挑选得分最高的行为
        allItems = allItems.stream().filter(item -> !skuSet.contains(item.triggerKey())).collect(Collectors.toList());
        Map<String, Double> skuScoreMap = allItems.stream()
            .collect(Collectors.groupingBy(TriggerItem::triggerKey,
                    Collectors.summingDouble(TriggerItem::triggerScore)));
        for (TriggerItem item : allItems) {
            String sku = item.triggerKey();
            item.setFieldValue("priority", otherPriority);
            item.setFieldValue("triggerScore", skuScoreMap.getOrDefault(sku, 0.0));
        }
        allItems.sort((a, b) -> Double.compare(b.triggerScore(), a.triggerScore()));
        for (TriggerItem item : allItems) {
            if (finalItems.size() >= allNum) {
                break;
            }
            if (!skuSet.contains(item.triggerKey())) {
                skuSet.add(item.triggerKey());
                finalItems.add(item);
            }
        }

        MaterialItems emitItem = MaterialItems.fromTriggerItems(finalItems);
        if (emitOutputData(emitItem, 0, MaterialItems.class, emitItem.getOutputCount()) != 0) {
            LogUtil.error("emit {} failed", this.getClass());
        }

        return 0;
    }

    private TriggerItem buildBehaviorTriggerItem(long skuId, long ts, Double triggerScore) {
        TriggerItem item = new TriggerItem();
        item.triggerKey(Long.toString(skuId));
        item.timeStamp(ts);
        item.triggerScore(triggerScore);
        item.triggerType(TriggerType.SKU);
        Map<String, Object> source = new HashMap<>();
        item.triggerName(getRecallConfig().getMatchName());
        item.source(source);
        return item;
    }

    /**
     * 根据TriggerItem的时间戳计算时间衰减得分 时间越近得分越高，使用指数衰减函数
     * @param ts 时间戳
     * @param weight 权重
     * @return 时间衰减后的得分
     */
    private Double calculateBehavScore(long ts, Double weight) {
        long currentTime = System.currentTimeMillis();
        long timeDiff = currentTime - ts;

        // 如果时间戳异常（未来时间），返回权重值
        if (timeDiff < 0) {
            return weight;
        }

        // 时间差转换为小时
        double hoursDiff = timeDiff / (1000.0 * 60 * 60);

        // 使用指数衰减函数：exp(-decayRate * hours)
        // decayRate 控制衰减速度，值越大衰减越快
        double decayRate = 0.05;
        double decayFactor = Math.max(0.001, Math.exp(-decayRate * hoursDiff));

        return weight * decayFactor;
    }

}
