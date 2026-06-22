package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.map.MapUtil;
import com.alibaba.fastjson2.JSONObject;
import com.google.common.collect.ImmutableBiMap;
import com.google.common.collect.Maps;
import com.jd.datacenter.model.proto.item.ItemServiceRequestProto;
import com.jd.datacenter.model.proto.user.UserInfoProto;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.third.BehaviorUserFeatureInvoker;
import com.jd.gie.content.recall.basic.operator.third.ItemFeatureInvoker;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.NegativeFeedbackConfig;
import com.jd.gie.content.recall.basic.operator.utils.PVLogInfoUtils;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.core.model.util.FieldNameEnumUtils;
import com.jd.gie.framework.common.config.context.ContextHolder;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.model.features.UserBehaviorFeature;
import com.jd.ninen.entity.Item;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;

import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * 先按维度搜不同的负反馈id, 然后后续过滤vid,tag,author多维度
 */
@Slf4j
@Data
public class VideoNegativeFeedbackRecallProcessor extends FlowProcessor {

    private final static String ZERO_STRING = "0";

    private NegativeFeedbackConfig negativeFeedbackConfig = new NegativeFeedbackConfig();

    private List<String> featureList;

    private static final String NEGATIVE_FEEDBACK_DATASOURCE_ID = "video_negative_feedback";

    public static final Map<String, String> USER_VIDEO_LEVEL_TWO_INDEX_MAPPING = new ImmutableBiMap.Builder<String, String>()
        .put("video_user_id", "ContentRecVideoFeatureInfoProto.video_user_id")
        .put("video_sku_list", "ContentRecVideoFeatureInfoProto.video_sku_list")
        .put("cid3", "ContentRecVideoFeatureInfoProto.cid3")
        .put("classify_632_l4_list", "ContentRecVideoFeatureInfoProto.classify_632_l4_list")
        .build();

    @Override
    public int config(Object originOption, Consumer<Object> option) {
        return super.config(originOption, option);
    }

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getAnonymousEmit(0).declareType(ProcessContext.class);
        return true;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        negativeFeedbackConfig.setOptionConfigKey(option());

        String features = (String) processorConfig.get("features");
        featureList = Arrays.asList(features.split(","));
        negativeFeedbackConfig.setDataSource((String) processorConfig.getOrDefault(ConstantsConfig.DATA_SOURCE, null));
        negativeFeedbackConfig
            .setItemDataSource((String) processorConfig.getOrDefault(ConstantsConfig.ITEM_DATA_SOURCE, null));
        negativeFeedbackConfig.setTimeout((Integer) processorConfig.getOrDefault(ConstantsConfig.TIMEOUT, 40));
        // 默认30天
        negativeFeedbackConfig
            .setWithinMinute((Integer) processorConfig.getOrDefault(ConstantsConfig.WITHIN_MINUTE, 43200));
        negativeFeedbackConfig.setDatasourceId((String) (processorConfig.get(ConstantsConfig.DATASOURCE_ID)));
        negativeFeedbackConfig.setCache((Boolean) (processorConfig.get(ConstantsConfig.CACHE)));

        if (processorConfig.get(ConstantsConfig.NEGATIVE_FEEDBACK_TYPE) != null) {
            Map<String, String> nfType = (Map<String, String>) processorConfig
                .get(ConstantsConfig.NEGATIVE_FEEDBACK_TYPE);
            if (MapUtil.isNotEmpty(nfType)) {
                Map<Integer, String> negativeFeedbackMap = new HashMap<>();
                nfType.forEach((k, v) -> negativeFeedbackMap.put(Integer.valueOf(k), v));
                negativeFeedbackConfig.setNegativeFeedbackType(negativeFeedbackMap);
            }
        }
        if (processorConfig.get(ConstantsConfig.RECALL_EXTRA_FIELDS) != null) {
            LogUtil.debug("nodeattr=:{}", processorConfig.get(ConstantsConfig.RECALL_EXTRA_FIELDS));
            List<JSONObject> jsonObjectList = (List<JSONObject>) processorConfig
                .get(ConstantsConfig.RECALL_EXTRA_FIELDS);
            Map<String, String> columnDimension = new HashMap<>();
            Map<String, String> reasonDimension = new HashMap<>();
            Map<String, String> reasonColumn = new HashMap<>();
            for (JSONObject item : jsonObjectList) {
                columnDimension.put(item.getString(ConstantsConfig.RECALL_COLUMN),
                        item.getString(ConstantsConfig.RECALL_DIMENSION));
                reasonDimension.put(item.getString(ConstantsConfig.REASON),
                        item.getString(ConstantsConfig.RECALL_DIMENSION));
                reasonColumn.put(item.getString(ConstantsConfig.REASON), item.getString(ConstantsConfig.RECALL_COLUMN));
            }
            negativeFeedbackConfig.setColumnDimension(columnDimension);
            negativeFeedbackConfig.setReasonColumn(reasonColumn);
            negativeFeedbackConfig.setReasonDimension(reasonDimension);
        }
        return negativeFeedbackConfig;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        return true;
    }

    @Override
    protected void preExecute() {
        super.preExecute();
    }

    @Override
    public int doProcess() {
        try {
            ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);
            String pin = processContext.getRequest().getPin();
            if (StringUtils.isBlank(pin)) {
                return emitOutputData(processContext, 0, ProcessContext.class, 1);
            }

            List<Item> videoIds = getVideoIds(processContext, negativeFeedbackConfig);
            if (CollectionUtils.isEmpty(videoIds)) {
                return emitOutputData(processContext, 0, ProcessContext.class, 1);
            }

            Map<String, Set<String>> feedBackIds = getNegativeFeedBackIds(videoIds);

            Map<String, ContextHolder<Object>> contextHolderMap = processContext.getContextData();
            Map<String, Map<String, Set<String>>> multiDimFilters;
            if (contextHolderMap.containsKey(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)) {
                multiDimFilters = (Map<String, Map<String, Set<String>>>) contextHolderMap
                    .get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)
                    .getValue();
                if (multiDimFilters == null) {
                    multiDimFilters = new HashMap<>();
                    processContext.addContextData(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY, multiDimFilters);
                }
            }
            else {
                multiDimFilters = new HashMap<>();
                processContext.addContextData(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY, multiDimFilters);
            }

            for (Map.Entry<String, Set<String>> entry : feedBackIds.entrySet()) {
                String dimension = entry.getKey();
                Map<String, Set<String>> dimFilters = multiDimFilters.computeIfAbsent(dimension, k -> new HashMap<>());
                dimFilters.put(NEGATIVE_FEEDBACK_DATASOURCE_ID + "_" + dimension, entry.getValue());

                LogUtil.info("{}:{}", dimension, entry.getValue());
                PVLogInfoUtils.log(dimension, entry.getValue());
            }

            return emitOutputData(processContext, 0, ProcessContext.class, 1);
        }
        catch (Exception e) {
            LogUtil.error("NegativeFeedbackRecallOp error", e);
        }
        return -1;
    }

    @Override
    protected CommonRecallConfig getRecallConfig() {
        return negativeFeedbackConfig;
    }

    private List<Item> getVideoIds(ProcessContext processContext, NegativeFeedbackConfig negativeFeedbackConfig) {
        // 测试 start
        List<Item> feedbackItemList = new ArrayList<>();
        BehaviorUserFeatureInvoker invoker = new BehaviorUserFeatureInvoker(
                negativeFeedbackConfig.getDataSource(processContext));
        List<FieldNameEnum> features = new ArrayList<>();
        features.add(UserBehaviorFeature.public_user_negative_feedback);
        invoker.setFeatures(features);
        invoker.setPin(processContext.getRequest().getPin());
        invoker.setBizId(processContext.getRequest().getBizId());
        UserInfoProto.UserBehaviorInfo.PublicUserNegativeFeedback publicUserNegativeFeedback = getPublicUserNegativeFeedback(
                invoker);
        if (publicUserNegativeFeedback == null) {
            return feedbackItemList;
        }

        long currentTime = System.currentTimeMillis();
        for (UserInfoProto.UserBehaviorInfo.PublicUserNegativeFeedback.DetailInfo detailInfo : publicUserNegativeFeedback
            .getBehaviorDetailsList()) {
            if (detailInfo.hasEntityId()) {
                Item masterItem = new Item(String.valueOf(detailInfo.getEntityId()));
                Map<String, Item> attr = new HashMap<>();
                if (detailInfo.hasTs()) {
                    long expireTime = detailInfo.getTs() + negativeFeedbackConfig.getWithinMinute() * 60 * 1000;
                    if (expireTime < currentTime) {
                        continue;
                    }
                    Item ts = new Item(String.valueOf(expireTime));
                    attr.put(ConstantsConfig.TS, ts);
                }
                if (detailInfo.hasReason()) {
                    Item reason = new Item(String.valueOf(detailInfo.getReason()));
                    String resStr = negativeFeedbackConfig.getNegativeFeedbackType()
                        .get(Integer.valueOf(reason.getItemId()));
                    reason.setItemId(resStr);
                    attr.put(ConstantsConfig.REASON, reason);
                }
                if (MapUtil.isNotEmpty(attr)) {
                    masterItem.setAttr(attr);
                }
                feedbackItemList.add(masterItem);
            }
        }
        return feedbackItemList;
    }

    private static UserInfoProto.UserBehaviorInfo.PublicUserNegativeFeedback getPublicUserNegativeFeedback(
            BehaviorUserFeatureInvoker invoker) {
        Map<String, Map<FieldNameEnum, Object>> stringMapMap = invoker.doInvoke().orElse(Maps.newHashMap());
        UserInfoProto.UserBehaviorInfo.PublicUserNegativeFeedback publicUserNegativeFeedback = null;
        for (Map<FieldNameEnum, Object> innerMap : stringMapMap.values()) {
            if (innerMap == null || innerMap.isEmpty()) {
                continue;
            }
            for (Object obj : innerMap.values()) {
                if (obj instanceof List) {
                    List<?> list = (List<?>) obj;
                    if (!list.isEmpty()
                            && list.get(0) instanceof UserInfoProto.UserBehaviorInfo.PublicUserNegativeFeedback) {
                        publicUserNegativeFeedback = (UserInfoProto.UserBehaviorInfo.PublicUserNegativeFeedback) list
                            .get(0);
                        break;
                    }
                }
            }
            if (publicUserNegativeFeedback != null) {
                break;
            }
        }
        return publicUserNegativeFeedback;
    }

    private Map<String, Set<String>> getNegativeFeedBackIds(List<Item> ids) {
        // 查询video其他的维度也作为过滤条件，比如视频有tag，作者，那么就把目前同样视频符合这些维度的都过滤掉。
        Map<String, Set<String>> finalResult = new HashMap<>();
        ItemFeatureInvoker itemFeatureInvoker = new ItemFeatureInvoker(negativeFeedbackConfig.getItemDataSource());
        itemFeatureInvoker.setTimeout(negativeFeedbackConfig.getTimeout());

        List<FieldNameEnum> featureEnums = featureList.stream().map(x -> {
            if (USER_VIDEO_LEVEL_TWO_INDEX_MAPPING.containsKey(x)) {
                return FieldNameEnumUtils.getFieldName(USER_VIDEO_LEVEL_TWO_INDEX_MAPPING.get(x));
            }
            else {
                return null;
            }
        }).filter(Objects::nonNull).collect(Collectors.toList());
        itemFeatureInvoker.setItemType(ItemServiceRequestProto.ItemType.VIDEO);
        itemFeatureInvoker.setFeatures(featureEnums);
        itemFeatureInvoker
            .setItemIds(ids.stream().map(i -> Long.parseLong(i.getItemId())).collect(Collectors.toList()));

        Map<Long, Map<FieldNameEnum, Object>> resp = itemFeatureInvoker.doInvoke().orElse(new HashMap<>());
        for (Item item : ids) {
            String itemReason = item.getAttr().get("reason").getItemId();
            String column = negativeFeedbackConfig.getReasonColumn().get(itemReason);
            if (ZERO_STRING.equals(column)) {
                // 主维度
                Set<String> sets = finalResult.computeIfAbsent(negativeFeedbackConfig.getColumnDimension().get(column),
                        k -> new HashSet<>());
                sets.add(item.getItemId());
            }
            else {
                // 其他维度
                Map<FieldNameEnum, Object> idResult = resp.get(Long.parseLong(item.getItemId()));
                if (idResult == null) {
                    continue;
                }
                for (Map.Entry<FieldNameEnum, Object> fieldNameEnumObjectEntry : idResult.entrySet()) {
                    String index = fieldNameEnumObjectEntry.getKey().getIndex() + "";
                    if (!column.equals(index)) {
                        continue;
                    }
                    Set<String> sets = finalResult.computeIfAbsent(negativeFeedbackConfig.getColumnDimension()
                        .get(fieldNameEnumObjectEntry.getKey().getIndex() + ""), k -> new HashSet<>());
                    if (fieldNameEnumObjectEntry.getValue() instanceof Long) {
                        String id = fieldNameEnumObjectEntry.getValue().toString();
                        if (!ZERO_STRING.equals(id)) {
                            sets.add(fieldNameEnumObjectEntry.getValue().toString());
                        }
                    }
                    else if (fieldNameEnumObjectEntry.getValue() instanceof List) {
                        ((List) fieldNameEnumObjectEntry.getValue()).stream().map(i -> i.toString()).forEach(i -> {
                            if (ZERO_STRING.equals(i)) {
                                return;
                            }
                            sets.add((String) i);
                        });
                    }
                }
            }
        }

        return finalResult;
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.CONTEXT;
    }

}
