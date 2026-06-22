package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.lang.Opt;
import com.google.common.collect.ImmutableBiMap;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.jd.datacenter.model.proto.user.UserInfoProto;
import com.jd.fastjson.JSON;
import com.jd.gie.content.recall.basic.model.data.FilterOperationConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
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
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Data
public class UserBehaviorsFetchProcessor extends TriggerFetchProcessor {

    private static String behavior_emit_format = "user_sku_behavior_%s_trigger";

    public static final Map<String, String> USER_SKU_BEHAVIOR_LEVEL_TWO_INDEX_MAPPING = new ImmutableBiMap.Builder<String, String>()
        .put(UserBeahviorEnum.CLICK.getBehavior(), "UserBehaviorInfo.user_click_sku")
        .put(UserBeahviorEnum.BROWSE.getBehavior(), "UserBehaviorInfo.user_browse_sku")
        .put(UserBeahviorEnum.ORDER.getBehavior(), "UserBehaviorInfo.user_order_sku")
        .put(UserBeahviorEnum.QUERY.getBehavior(), "UserBehaviorInfo.user_query_key")
        .put(UserBeahviorEnum.FOLLOW.getBehavior(), "UserBehaviorInfo.user_follow_sku")
        .put(UserBeahviorEnum.CART.getBehavior(), "UserBehaviorInfo.user_add_cart_sku")
        .build();

    private UserBehaviorsFilterConfig filterConfig;

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        declareAllAnonymousEmitType(MaterialItems.class);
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
        String behaviors = (String) processorConfig.get("behaviors");
        recallConfig.setBehaviorList(Arrays.asList(behaviors.split(",")));
        recallConfig.setBehaviorLimit((Map<String, Integer>) processorConfig.get("behaviorLimit"));
        recallConfig.setBehaviorLimitParamName((String) processorConfig.get("behaviorLimitParamName"));
        if (processorConfig.containsKey("behaviorTriggerScore")) {
            recallConfig.setBehaviorTriggerScore(
                    ((Map<String, BigDecimal>) processorConfig.get("behaviorTriggerScore")).entrySet()
                        .stream()
                        .collect(Collectors.toMap(Map.Entry::getKey, x -> x.getValue().doubleValue())));
        }
        if (processorConfig.containsKey("behaviorFilterConfig")) {
            filterConfig = JSON.parseObject(JSON.toJSONString(processorConfig.get("behaviorFilterConfig")),
                    UserBehaviorsFilterConfig.class);
        }

        return recallConfig;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);

        List<FieldNameEnum> featureEnums = getRecallConfig().getBehaviorList().stream().map(x -> {
            if (USER_SKU_BEHAVIOR_LEVEL_TWO_INDEX_MAPPING.containsKey(x)) {
                return FieldNameEnumUtils.getFieldName(USER_SKU_BEHAVIOR_LEVEL_TWO_INDEX_MAPPING.get(x));
            }
            else {
                return null;
            }
        }).filter(Objects::nonNull).collect(Collectors.toList());

        Map<FieldNameEnum, Integer> fieldLimitMap = null;
        Map<String, Integer> limitMap = RecallParamUtils.getParamBehaviorLimit(processContext, getRecallConfig());
        if (limitMap != null) {
            fieldLimitMap = limitMap.entrySet()
                .stream()
                .filter(x -> USER_SKU_BEHAVIOR_LEVEL_TWO_INDEX_MAPPING.containsKey(x.getKey()))
                .collect(Collectors.toMap(
                        x -> FieldNameEnumUtils.getFieldName(USER_SKU_BEHAVIOR_LEVEL_TWO_INDEX_MAPPING.get(x.getKey())),
                        Map.Entry::getValue));
        }

        BehaviorUserFeatureInvoker userFeatureInvoker = new BehaviorUserFeatureInvoker(
                getRecallConfig().getDataSource(processContext));
        userFeatureInvoker.setFeatures(featureEnums);
        userFeatureInvoker.setPin(processContext.getRequest().getPin());
        userFeatureInvoker.setBizId(processContext.getRequest().getBizId());
        userFeatureInvoker.setDimensionLimitMap(fieldLimitMap);

        Row userInfo = Opt.ofNullable(processContext.getRequest().getPin())
            .filter(StringUtils::hasText)
            .map(pin -> getRecallConfig().getCache()
                    ? CommonMethods.addFeaturesWithCache(userFeatureInvoker,
                            Lists.newArrayList(KeyPair.from(pin, featureEnums)), CacheTypeEnum.USER_FEATURE)
                    : userFeatureInvoker.doInvoke().orElse(Maps.newHashMap()))
            .filter(map -> !CollectionUtils.isEmpty(map))
            .map(map -> {
                Map.Entry<String, Map<FieldNameEnum, Object>> entry = map.entrySet().iterator().next();
                return new Row().setId(entry.getKey()).putEnumKeyMap(entry.getValue());
            })
            .orElse(new Row());

        Map<String, List<TriggerItem>> result = parseBehaviorTrigger(userInfo, getRecallConfig().getTriggerType(),
                processContext.getRequest().getPin());
        int i = 0;
        for (; i < getRecallConfig().getBehaviorList().size(); i++) {
            String behavior = getRecallConfig().getBehaviorList().get(i);
            String outputName = String.format(behavior_emit_format, behavior);
            List<TriggerItem> items = result.getOrDefault(behavior, Collections.emptyList());
            LogUtil.info("{} trigger {} count:{}", vertex.toString(), outputName, items.size());
            MaterialItems emitItem = MaterialItems.fromTriggerItems(items);
            if (emitOutputData(emitItem, i, MaterialItems.class, emitItem.getOutputCount()) != 0) {
                LogUtil.error("emit {} failed", outputName);
            }
        }

        return 0;
    }

    private Map<String, List<TriggerItem>> parseBehaviorTrigger(Row userInfo, TriggerType triggerType, String pin) {
        CommonRecallConfig recallConfig = getRecallConfig();
        if ("index".equals(recallConfig.getTriggerSortStrategy())) {
            return parseTriggerIndexOrder(userInfo, triggerType, pin);
        }
        else if ("rank".equals(recallConfig.getTriggerSortStrategy())) {
            return parseTriggerSorted(userInfo, triggerType, pin);
        }
        else if ("random".equals(recallConfig.getTriggerSortStrategy())) {
            return parseTriggerRandom(userInfo, triggerType, pin);
        }
        else {
            LogUtil.warn("not support trigger sort strategy type:{}", recallConfig.getTriggerSortStrategy());
            return parseTriggerIndexOrder(userInfo, triggerType, pin);
        }
    }

    private Map<String, List<TriggerItem>> parseTriggerSorted(Row userInfo, TriggerType triggerType, String pin) {
        return parseTriggerIndexOrder(userInfo, triggerType, pin);
    }

    private Map<String, List<TriggerItem>> parseTriggerRandom(Row userInfo, TriggerType triggerType, String pin) {
        return parseTriggerIndexOrder(userInfo, triggerType, pin);
    }

    private Map<String, List<TriggerItem>> parseTriggerIndexOrder(Row userInfo, TriggerType triggerType, String pin) {
        Map<String, List<TriggerItem>> result = Maps.newHashMap();
        Map<String, Integer> limitMap = RecallParamUtils
            .getParamBehaviorLimit(getAnonymousInput(ProcessContext.class, 0), getRecallConfig());
        for (String behavior : getRecallConfig().getBehaviorList()) {
            String fieldName = USER_SKU_BEHAVIOR_LEVEL_TWO_INDEX_MAPPING.get(behavior);
            Double triggerScore = getRecallConfig().getBehaviorTriggerScore().getOrDefault(behavior, 0.0);
            int limit = limitMap != null ? limitMap.getOrDefault(behavior, Integer.MAX_VALUE) : Integer.MAX_VALUE;
            FieldNameEnum field = FieldNameEnumUtils.getFieldName(fieldName);
            if (field.getFieldType() == FieldNameEnum.FieldType.LIST) {
                List<Object> values = userInfo.getFieldValue(field);
                if (CollectionUtils.isEmpty(values)) {
                    LogUtil.debug("{} {} behavior {} empty", vertex.getName(), pin, behavior);
                    continue;
                }
                List<TriggerItem> items = null;
                if (behavior.equals(UserBeahviorEnum.CLICK.getBehavior())) {
                    items = values.stream()
                        .flatMap(x -> buildUserClickSkuTriggerItem((UserInfoProto.UserBehaviorInfo.UserClickSku) x,
                                triggerScore, triggerType,
                                filterConfig == null ? null : filterConfig.getBehaviorFilters().get(behavior))
                            .stream())
                        .limit(limit)
                        .collect(Collectors.toList());
                }
                else if (behavior.equals(UserBeahviorEnum.BROWSE.getBehavior())) {
                    items = values.stream().map(x -> {
                        long skuId = ((UserInfoProto.UserBehaviorInfo.UserBrowseSku) x).getSkuId();
                        return buildBehaviorTriggerItem(skuId, triggerScore, triggerType);
                    }).limit(limit).collect(Collectors.toList());
                }
                else if (behavior.equals(UserBeahviorEnum.ORDER.getBehavior())) {
                    items = values.stream()
                        .flatMap(x -> ((UserInfoProto.UserBehaviorInfo.UserOrderSku) x).getOrderSkuItemList().stream())
                        .map(x -> {
                            long skuId = x.getSkuId();
                            return buildBehaviorTriggerItem(skuId, triggerScore, triggerType);
                        })
                        .limit(limit)
                        .collect(Collectors.toList());
                }
                else if (behavior.equals(UserBeahviorEnum.FOLLOW.getBehavior())) {
                    items = values.stream().map(x -> {
                        long skuId = ((UserInfoProto.UserBehaviorInfo.UserFollowSku) x).getSkuId();
                        return buildBehaviorTriggerItem(skuId, triggerScore, triggerType);
                    }).limit(limit).collect(Collectors.toList());
                }
                else if (behavior.equals(UserBeahviorEnum.CART.getBehavior())) {
                    items = values.stream().map(x -> {
                        long skuId = ((UserInfoProto.UserBehaviorInfo.UserAddCartSku) x).getSkuId();
                        return buildBehaviorTriggerItem(skuId, triggerScore, triggerType);
                    }).limit(limit).collect(Collectors.toList());
                }
                else if (behavior.equals(UserBeahviorEnum.QUERY.getBehavior())) {
                    items = values.stream().map(x -> {
                        String query = ((UserInfoProto.UserBehaviorInfo.UserQueryKey) x).getKeyword();
                        long ts = ((UserInfoProto.UserBehaviorInfo.UserQueryKey) x).getTs();
                        return buildBehaviorTriggerItem(query, ts, triggerScore, triggerType);
                    }).limit(limit).collect(Collectors.toList());
                }
                else {
                    LogUtil.error("not support behavior type:{}", behavior);
                }
                if (items != null) {
                    result.put(behavior, items);
                }
            }
            else {
                LogUtil.error("not support behavior value type:{}", field.getFieldType());
            }
        }
        return result;
    }

    private TriggerItem buildBehaviorTriggerItem(long skuId, Double triggerScore, TriggerType triggerType) {
        TriggerItem item = new TriggerItem();
        item.triggerKey(Long.toString(skuId));
        item.triggerScore(triggerScore);
        item.triggerType(triggerType);
        return item;
    }

    private TriggerItem buildBehaviorTriggerItem(String query, long ts, Double triggerScore, TriggerType triggerType) {
        TriggerItem item = new TriggerItem();
        item.triggerKey(query);
        item.timeStamp(ts);
        item.triggerScore(triggerScore);
        item.triggerType(triggerType);
        return item;
    }

    private List<TriggerItem> buildUserClickSkuTriggerItem(UserInfoProto.UserBehaviorInfo.UserClickSku userClickSku,
            Double triggerScore, TriggerType triggerType, List<FilterOperationConfig> filterConfig) {
        if (filterConfig != null) {
            for (FilterOperationConfig config : filterConfig) {
                if ("site".equals(config.getField())) {
                    if (!config.getOperation().eval(userClickSku.getSite(), config.getValue())) {
                        return Collections.emptyList();
                    }
                }
            }
        }

        List<UserInfoProto.UserBehaviorInfo.BehaviorDetailInfo> behaviorDetails = userClickSku.getBehaviorDetailsList();
        if (CollectionUtils.isEmpty(behaviorDetails)) {
            return Collections.emptyList();
        }

        long currentTs = System.currentTimeMillis();
        List<TriggerItem> result = new ArrayList<>(behaviorDetails.size());
        for (UserInfoProto.UserBehaviorInfo.BehaviorDetailInfo detail : behaviorDetails) {
            boolean passFilter = true;
            if (filterConfig != null) {
                for (FilterOperationConfig config : filterConfig) {
                    if ("ts".equals(config.getField())) {
                        long tsValue = currentTs - detail.getTs();
                        if (!config.getOperation().eval(tsValue, config.getValue())) {
                            passFilter = false;
                            break;
                        }
                    }
                }
            }
            if (passFilter) {
                for (Long skuId : detail.getSkuIdList()) {
                    result.add(buildBehaviorTriggerItem(skuId, triggerScore, triggerType));
                }
            }
        }
        return result;
    }

    @Data
    public static class UserBehaviorsFilterConfig {

        private Map<String, List<FilterOperationConfig>> behaviorFilters;

    }

}
