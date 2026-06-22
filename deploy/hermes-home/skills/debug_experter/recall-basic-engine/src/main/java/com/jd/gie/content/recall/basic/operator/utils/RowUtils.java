package com.jd.gie.content.recall.basic.operator.utils;

import com.google.common.base.Splitter;
import com.google.common.base.Strings;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.jd.gie.core.model.base.AllFieldName;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.core.model.util.FieldNameEnumUtils;
import com.jd.gie.framework.common.model.features.*;
import com.jd.gie.framework.common.util.Opt16;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brAuthorId;

public class RowUtils {

    public static final String CID3_CATEGORY = "cid3";

    public static final String PRODUCT_WORDS = "productWords";

    public static final String NEW_PRODUCT_WORDS = "newProductWords";

    public static final String SKU_IDS = "skuIds";

    public static final String VIDEO_MAIN_TITLE = "videoMainTitle";

    public static final String ITEM_ID = "itemId";

    public static final String SHOP_ID = "shopId";

    public static final String AUTHOR_ID = "authorId";

    public static final String BRAND_ID = "brandId";

    public static final String PID = "pid";

    public static final String VID = "vid";

    public static final String MAIN_SKU_IDS = "mainSkuIds";

    public static final Comparator<Row> ROW_COMPARATOR = ((Comparator<Row>) (o1, o2) -> {
        int[] extPriorityArr1 = o1.getFieldValue("ext_priority_arr");
        int[] extPriorityArr2 = o2.getFieldValue("ext_priority_arr");
        if (Objects.isNull(extPriorityArr1) || Objects.isNull(extPriorityArr2)) {
            return 0;
        }
        int length = Math.min(extPriorityArr1.length, extPriorityArr2.length);
        for (int i = 0; i < length; i++) {
            int result = Integer.compare(extPriorityArr1[i], extPriorityArr2[i]);
            if (result != 0) {
                return result; // 若某一位不同，则按该位大小返回
            }
        }
        return 0;
    }).thenComparing((Row key) -> key.getFieldValue(AllFieldName.priority, 10))
        .thenComparingDouble((Row key) -> -key.getFieldValue(AllFieldName.score, 0D));

    private static final String VIDEO_CONTENT_TYPE = "videoContentType";

    public static final String DELIVER_MODE = "deliverMode";

    private static final String NORMAL_ITEM = "normalItem";

    private static final String WHITELIST_ITEM = "whitelistItem";

    public static final String LIVE_CID3_EXPO = "cid3Expo";

    private static final String RECALL_WEIGHT = "recallWeight";

    private static final String DEAL_PRICE = "dealPrice";

    private static final String BI_TYPE = "biType";

    private static final String BI_MESSAGE = "biMessage";

    private static final String POP_SKU = "popSKU";

    private static final Integer DEFAULT_PRIORITY = 10;

    private static final String POOLID = "poolId";

    private static final Set<Integer> SHOP_LIVE_SET = ImmutableSet.of(103, 104, 105);

    public static List<Object> getPropertyAsStringList(Row item, String fieldName, List<Object> limitValueList,
            Map<Object, Object> mappedValue) {
        if (Strings.isNullOrEmpty(fieldName)) {
            return Collections.emptyList();
        }
        List<String> fieldList = new ArrayList<>(Splitter.on(".").limit(2).splitToList(fieldName));
        if (fieldList.isEmpty()) {
            return Collections.emptyList();
        }
        FieldNameEnum fieldNameEnum;
        if (fieldList.size() == 1) {
            fieldNameEnum = FieldNameEnumUtils.getFieldName(fieldName);
            if (Objects.isNull(fieldNameEnum)) {
                return Collections.emptyList();
            }
            List<Object> results = getPropertyAsStringList(item, fieldNameEnum, limitValueList);
            for (int i = 0; i < results.size(); ++i) {
                if (mappedValue.get(results.get(i)) != null) {
                    results.set(i, mappedValue.get(results.get(i)));
                }
            }
            return results.stream().distinct().collect(Collectors.toList());
        }
        // size = 2
        String firstField = fieldList.get(0);
        fieldNameEnum = FieldNameEnumUtils.getFieldName(firstField);
        if (Objects.isNull(fieldNameEnum)) {
            return Collections.emptyList();
        }
        if (fieldNameEnum.getClazz() == DataSet.class) {
            DataSet<Row> subDataSet = item.getFieldValue(fieldNameEnum);
            if (subDataSet != null && subDataSet.getData().size() == 1) {
                Row subRow = subDataSet.getData().get(0);
                return getPropertyAsStringList(subRow, fieldList.get(1), limitValueList, mappedValue);
            }
        }
        return Collections.emptyList();
    }

    public static List<Object> getPropertyAsStringList(Row item, String fieldName) {
        FieldNameEnum fieldNameEnum = FieldNameEnumUtils.getFieldName(fieldName);
        if (Objects.isNull(fieldNameEnum)) {
            return Collections.emptyList();
        }
        return getPropertyAsStringList(item, fieldNameEnum, null);
    }

    public static List<Object> getPropertyAsStringList(Row item, FieldNameEnum fieldNameEnum,
            List<Object> limitValueList) {
        List<Object> results = Lists.newArrayList();
        switch (fieldNameEnum.getName()) {
            case NEW_PRODUCT_WORDS:
                String newProductWords = item.getFieldValue(ContentRecSkuViewType.pw3_ids);
                if (!StringUtils.isEmpty(newProductWords)) {
                    results.addAll(Splitter.on(",")
                        .splitToList(newProductWords)
                        .stream()
                        .filter(word -> !Strings.isNullOrEmpty(word))
                        .collect(Collectors.toList()));
                }
                return results;
            case PRODUCT_WORDS:
                String productWord = item.getFieldValue(ContentRecSkuViewType.product_word);
                if (StringUtils.isNotEmpty(productWord)) {
                    results.addAll(Splitter.on(",")
                        .splitToList(productWord)
                        .stream()
                        .filter(word -> !Strings.isNullOrEmpty(word))
                        .collect(Collectors.toList()));
                }
                return results;
            case NORMAL_ITEM:
                Integer normalDeliverMode = item.getFieldValue(AllFieldName.deliverMode);
                if (normalDeliverMode != null && normalDeliverMode == 0) {
                    results.add(1);
                }
                return results;
            case WHITELIST_ITEM:
                Integer whitelistDeliverMode = item.getFieldValue(AllFieldName.deliverMode);
                if (whitelistDeliverMode != null && whitelistDeliverMode == 6) {
                    results.add(6);
                }
                return results;
            case LIVE_CID3_EXPO:
                Integer liveAuthorType = item.getFieldValue(ContentRecAnchorFeature.live_author_type);
                if (liveAuthorType != null && liveAuthorType != 0 && SHOP_LIVE_SET.contains(liveAuthorType)) {
                    DataSet<Row> skuDataSet = item.getFieldValue(AllFieldName.skuDataSet);
                    if (null == skuDataSet || CollectionUtils.isEmpty(skuDataSet.getData())
                            || null == skuDataSet.getData().get(0)) {
                        return results;
                    }

                    Row skuRow = skuDataSet.getData().get(0);
                    Long itemCid3 = skuRow.getFieldValue("cl_sku_cid3");
                    if (itemCid3 != null) {
                        results.add(itemCid3);
                    }
                    return results;
                }
        }
        switch (fieldNameEnum.getFieldType()) {
            case INTEGER:
                Opt16.ofNullable((Integer) item.getFieldValue(fieldNameEnum))
                    .filter(v -> v != 0)
                    .ifPresent(results::add);
                break;
            case LONG:
                Opt16.ofNullable((Long) item.getFieldValue(fieldNameEnum)).filter(v -> v != 0).ifPresent(results::add);
                break;
            case LIST:
                Opt16.ofNullable((List) item.getFieldValue(fieldNameEnum)).ifPresent(results::addAll);
                break;
            case STRING:
                Opt16.ofNullable((String) item.getFieldValue(fieldNameEnum))
                    .filter(StringUtils::isNotEmpty)
                    .ifPresent(results::add);
                break;
            case BOOLEAN:
                Opt16.ofNullable(item.getFieldValue(fieldNameEnum)).ifPresent(results::add);
                break;
        }
        return results;
    }

    public static List<Object> getPropertyAsStringList(Row item, String propertyName, List<Object> limitValueList) {
        List<Object> results = Lists.newArrayList();
        switch (propertyName) {
            case CID3_CATEGORY:
                Long cid3 = item.getFieldValue(AllFieldName.cid3);
                if (cid3 != null) {
                    results.add(cid3);
                }
                break;
            case PRODUCT_WORDS:
                String productWord = item.getFieldValue(ContentRecSkuViewType.product_word);
                if (StringUtils.isNotEmpty(productWord)) {
                    results.addAll(Splitter.on(",")
                        .splitToList(productWord)
                        .stream()
                        .filter(word -> !Strings.isNullOrEmpty(word))
                        .collect(Collectors.toList()));
                }
                break;
            case NEW_PRODUCT_WORDS:
                String newProductWords = item.getFieldValue(ContentRecSkuViewType.pw3_ids);
                if (!StringUtils.isEmpty(newProductWords)) {
                    results.addAll(Splitter.on(",")
                        .splitToList(newProductWords)
                        .stream()
                        .filter(word -> !Strings.isNullOrEmpty(word))
                        .collect(Collectors.toList()));
                }
                break;
            case ITEM_ID:
                String itemId = item.getId();
                if (itemId != null && !itemId.isEmpty()) {
                    results.add(itemId);
                }
                break;
            case AUTHOR_ID:
                Long authorId = item.getFieldValue(brAuthorId);
                if (authorId != null && authorId != 0) {
                    results.add(authorId);
                }
                break;
            case BRAND_ID:
                Long brandId = item.getFieldValue(AllFieldName.mainBrandId);
                if (brandId != null && brandId != 0) {
                    results.add(brandId);
                }
                break;
            case PID:
                String pid = item.getFieldValue(ContentRecSkuViewType.pid);
                if (!Strings.isNullOrEmpty(pid)) {
                    results.add(pid);
                }
                break;
            case VID:
                Integer vid = item.getFieldValue(ContentRecSkuViewType.sku_cover_pic_vid);
                if (vid != null) {
                    results.add(vid);
                }
                break;
            case MAIN_SKU_IDS:
                Long mainSkuIds = item.getFieldValue(SkuBaseFeature.main_brand_id);
                if (mainSkuIds != null) {
                    results.add(mainSkuIds);
                }
                break;
            case SHOP_ID:
                Long shopId = item.getFieldValue(SkuBaseFeature.shop_id);
                if (shopId != null) {
                    results.add(shopId);
                }
                break;
            case VIDEO_CONTENT_TYPE:
                // 1表示擦边视频
                /*
                 * Long shopId = item.getFieldValue(AllFieldName.shop_id); if
                 * (facetBO.getVideoContentType() != null && facetBO.getVideoContentType()
                 * == 1) { results.add(1); }
                 */
                break;
            case DELIVER_MODE:
                Integer deliverMode = item.getFieldValue(AllFieldName.deliverMode);
                if (deliverMode != null) {
                    results.add(deliverMode);
                }
                break;
            case NORMAL_ITEM:
                Integer normalDeliverMode = item.getFieldValue(AllFieldName.deliverMode);
                if (normalDeliverMode != null && normalDeliverMode == 0) {
                    results.add(1);
                }
                break;
            case WHITELIST_ITEM:
                Integer whitelistDeliverMode = item.getFieldValue(AllFieldName.deliverMode);
                if (whitelistDeliverMode != null && whitelistDeliverMode == 6) {
                    results.add(6);
                }
                break;
            case BI_TYPE:
                int biType = item.getFieldValue(BI_TYPE);
                if (biType != 0) {
                    results.add(biType);
                }
                break;
            case POOLID:
                results.add(item.getFieldValue(AllFieldName.poolId));
                break;
            default:
                /*
                 * if (item.data(propertyName)) {
                 * results.add(propertyMap.get(propertyName)); }
                 */
                break;
        }

        if (limitValueList != null) {
            results = results.stream().filter(limitValueList::contains).collect(Collectors.toList());
        }

        return results;
    }

    public static int compareTo(Row row1, Row row2) {
        return Objects.compare(row1, row2, ROW_COMPARATOR);
    }

    public static Map<String, Object> queryUserPortrait(Row userInfo) {
        Map<String, Object> userPortrait = Maps.newHashMap();
        userPortrait.put("predictiveSex_", userInfo.getFieldValue(UserLabelFeature.predictive_sex));
        userPortrait.put("predictiveAge_", userInfo.getFieldValue(UserLabelFeature.predictive_age));
        userPortrait.put("purchaseLevel_", userInfo.getFieldValue(UserLabelFeature.purchase_level));
        userPortrait.put("stayAddressCountyCode_", userInfo.getFieldValue(UserLabelFeature.send_address_province_code));
        userPortrait.put("education_", userInfo.getFieldValue(UserLabelFeature.education));
        userPortrait.put("jxzValue_", userInfo.getFieldValue(UserLabelFeature.jxz_value));
        userPortrait.put("cityTierLevel_", userInfo.getFieldValue(UserLabelFeature.city_tier_level));
        userPortrait.put("profession_", userInfo.getFieldValue(UserLabelFeature.profession));
        userPortrait.put("authorPreferScoreList",
                Lists.newArrayList((String) userInfo.getFieldValue(ContentRecUserFeature.author_prefer_score_detail)));
        userPortrait.put("userQueryProductNameList", Lists
            .newArrayList((String) userInfo.getFieldValue(ContentRecUserFeature.user_search_query_product_name)));
        userPortrait.put("userQuerySimAuthorRes",
                Lists.newArrayList((String) userInfo.getFieldValue(ContentRecUserFeature.user_query_sim_author)));
        userPortrait.put("userQuerySimAuthorWithLiveChannelRes", Lists
            .newArrayList((String) userInfo.getFieldValue(ContentRecUserFeature.user_query_sim_author_res_v2)));
        Optional.ofNullable(userInfo).ifPresent(info -> {
            for (Map.Entry<FieldNameEnum, Object> entry : info.data().entrySet()) {
                userPortrait.put(entry.getKey().getName(), entry.getValue());
            }
        });
        return userPortrait;
    }

    public static Object getRowProperty(Row item, String fieldName) {
        if (Strings.isNullOrEmpty(fieldName)) {
            return null;
        }
        List<String> fieldList = new ArrayList<>(Splitter.on(".").limit(2).splitToList(fieldName));
        if (fieldList.isEmpty()) {
            return null;
        }
        FieldNameEnum fieldNameEnum;
        if (fieldList.size() == 1) {
            // 尝试查询动态类型
            Object objectValue = item.getFieldValue(fieldName);
            if (objectValue != null) {
                return objectValue;
            }
            fieldNameEnum = FieldNameEnumUtils.getFieldName(fieldName);
            if (Objects.isNull(fieldNameEnum)) {
                return null;
            }
            return item.getFieldValue(fieldNameEnum);
        }
        // size = 2
        String firstField = fieldList.get(0);
        fieldNameEnum = FieldNameEnumUtils.getFieldName(firstField);
        if (Objects.isNull(fieldNameEnum)) {
            return null;
        }
        if (fieldNameEnum.getClazz() == DataSet.class) {
            DataSet<Row> subDataSet = item.getFieldValue(fieldNameEnum);
            if (subDataSet != null && subDataSet.getData().size() == 1) {
                Row subRow = subDataSet.getData().get(0);
                return getRowProperty(subRow, fieldList.get(1));
            }
        }
        return null;
    }

    public static Map<String, Object> parseItemPropertyMap(Row row, List<String> propertyNameList) {
        Map<String, Object> resultMap = Maps.newHashMap();
        propertyNameList.forEach(propertyName -> {
            resultMap.put(propertyName, getRowProperty(row, propertyName));
        });
        return resultMap;
    }

}
