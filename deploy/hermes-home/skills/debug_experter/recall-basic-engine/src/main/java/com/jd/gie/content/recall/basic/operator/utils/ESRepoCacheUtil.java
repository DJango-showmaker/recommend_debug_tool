package com.jd.gie.content.recall.basic.operator.utils;

import com.google.common.base.Joiner;
import com.jd.fastjson.JSON;
import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.jim.cli.Cluster;
import com.jd.ninen.entity.Item;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.graphengine.core.utils.StringUtils;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
public class ESRepoCacheUtil {

    private static final String cacheItemSep = "^";

    private static final Joiner CACHE_ITEM_JOINER = Joiner.on(cacheItemSep);

    private static final String columnSep = ";";

    private static final String mapFieldInnerSep = "&";

    private static final String keyValueSep = "=";

    private static final String listValueInnerSep = ",";

    public static List<ESRecallItem> getRemoteCacheResult(Cluster client, String cacheKey) {
        try {
            String result = client.get(cacheKey);
            if (StringUtils.isNotBlank(result)) {
                List<String> itemStrList = Arrays.asList(result.split(Pattern.quote(cacheItemSep)));
                List<ESRecallItem> items = itemStrList.stream()
                    .map(ESRepoCacheUtil::deserializeESRecallItem)
                    .collect(Collectors.toList());
                if (items.stream().anyMatch(Objects::isNull)) {
                    log.warn("cache result has null element, return null");
                    if (log.isDebugEnabled()) {
                        log.debug("cache result:{}, items:{}", result,
                                Joiner.on("^^")
                                    .join(items.stream()
                                        .map(x -> x == null ? "" : JSON.toJSONString(x))
                                        .collect(Collectors.toList())));
                    }
                    return null;
                }
                return items;
            }
            return null;
        }
        catch (Exception e) {
            log.warn("read remote cache error", e);
        }
        return null;
    }

    public static void storeRemoteCacheResult(Cluster client, String cacheKey, List<ESRecallItem> items, int ttl) {
        if (CollectionUtils.isEmpty(items)) {
            if (log.isDebugEnabled()) {
                log.debug("store remote cache result empty");
            }
            return;
        }
        try {
            String result = CACHE_ITEM_JOINER
                .join(items.stream().map(ESRepoCacheUtil::serializeESRecallItem).collect(Collectors.toList()));
            client.setEx(cacheKey, result, ttl, TimeUnit.MILLISECONDS);
            if (log.isDebugEnabled()) {
                log.debug("success to store remote cache:{}, result:{}", cacheKey, result);
            }
        }
        catch (Exception e) {
            log.warn("store remote cache error", e);
        }
    }

    public static String serializeESRecallItem(ESRecallItem item) {
        if (item == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        if (StringUtils.isEmpty(item.itemKey())) {
            return null;
        }
        sb.append(item.itemKey());
        if (item.matchScore() == null) {
            sb.append(columnSep);
            sb.append("0");
        }
        else {
            sb.append(columnSep);
            sb.append(item.matchScore());
        }
        if (item.extData() != null && !item.extData().isEmpty()) {
            sb.append(columnSep);
            sb.append(Joiner.on(mapFieldInnerSep).join(item.extData().entrySet().stream().map(x -> {
                if (x.getValue() == null) {
                    return null;
                }
                return x.getKey() + keyValueSep + x.getValue();
            }).filter(Objects::nonNull).collect(Collectors.toList())));
        }
        if (item.extMultiValueData() != null && !item.extMultiValueData().isEmpty()) {
            sb.append(columnSep);
            Joiner joiner = Joiner.on(listValueInnerSep);
            sb.append(Joiner.on(mapFieldInnerSep).join(item.extMultiValueData().entrySet().stream().map(x -> {
                if (CollectionUtils.isEmpty(x.getValue())) {
                    return null;
                }
                return x.getKey() + keyValueSep + joiner.join(x.getValue());
            }).filter(Objects::nonNull).collect(Collectors.toList())));
        }
        return sb.toString();
    }

    public static ESRecallItem deserializeESRecallItem(String str) {
        try {
            ESRecallItem item = new ESRecallItem();
            String[] columns = str.split(columnSep);
            if (log.isDebugEnabled()) {
                log.debug("deserialize from str:{}", str);
            }
            if (columns.length < 2) {
                log.warn("{} format error, {}", str, columns.length);
                return null;
            }
            item.itemKey(columns[0]);
            item.matchScore(Double.parseDouble(columns[1]));
            {
                if (columns.length > 2) {
                    String attrStr = columns[2];
                    String[] tempList = attrStr.split(mapFieldInnerSep);
                    Map<String, Item> itemArrMap = new HashMap<>();
                    for (String tempStr : tempList) {
                        String[] keyValue = tempStr.split(keyValueSep);
                        itemArrMap.put(keyValue[0], new Item(keyValue[1]));
                    }
                    item.extData().putAll(itemArrMap);
                }
            }

            {
                if (columns.length > 3) {
                    String attrStr = columns[3];
                    String[] tempList = attrStr.split(mapFieldInnerSep);
                    Map<String, List<String>> tempMap = new HashMap<>();
                    for (String tempStr : tempList) {
                        String[] keyValue = tempStr.split(keyValueSep);
                        tempMap.put(keyValue[0], Arrays.asList(keyValue[1].split(listValueInnerSep)));
                    }
                    item.extMultiValueData().putAll(tempMap);
                }
            }
            return item;
        }
        catch (Exception e) {
            log.warn("parse item result error {}", str, e);
        }
        return null;
    }

}
