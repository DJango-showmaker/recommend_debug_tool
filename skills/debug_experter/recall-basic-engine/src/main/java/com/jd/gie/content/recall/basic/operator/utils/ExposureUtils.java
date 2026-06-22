package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.ExpoItem;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.core.model.consts.StringPool;
import com.jd.gie.framework.common.config.context.ContextHolder;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.jim.cli.Cluster;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.CollectionUtils;

import java.lang.reflect.Array;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
public class ExposureUtils {

    public static List<BasicRecallItem> filter(ProcessContext processContext, List<BasicRecallItem> recallItemList,
            boolean filterByContent, boolean filterByAuthor, boolean filterBySku, Map<String, String> filterExtFields,
            CommonRecallConfig recallConfig, ExposureFilterStats stats) {
        // context信息默认过滤
        List<BasicRecallItem> result;
        if (recallConfig.isFilterContextData()) {
            int beforeSize = recallItemList.size();
            result = filterByContext(recallItemList, processContext);
            stats.contentFilterContext += beforeSize - result.size();
        }
        else {
            result = new ArrayList<>(recallItemList);
        }
        if (filterByContent) {
            Map<String, Set<String>> filtersSet = getMultiSourceContentFilters(processContext);
            if (!CollectionUtils.isEmpty(filtersSet)) {
                int beforeSize = result.size();
                List<BasicRecallItem> filtered = new ArrayList<>(beforeSize);
                for (BasicRecallItem x : result) {
                    if (x.skipFilter(recallConfig) || !filteredByContent(x.recallItemId(), filtersSet)) {
                        filtered.add(x);
                    }
                }
                result = filtered;
                stats.contentFilterCount += beforeSize - result.size();
            }
        }
        if (filterByAuthor) {
            Map<String, Set<String>> filtersSet = getMultiSourceAuthorFilters(processContext);
            if (!CollectionUtils.isEmpty(filtersSet)) {
                int beforeSize = result.size();
                List<BasicRecallItem> filtered = new ArrayList<>(beforeSize);
                for (BasicRecallItem x : result) {
                    if (x.skipFilter(recallConfig) || x.authorId() == null
                            || !filteredByAuthor(x.authorId(), filtersSet)) {
                        filtered.add(x);
                    }
                }
                result = filtered;
                stats.authorFilterCount += beforeSize - result.size();
            }
        }
        if (filterBySku) {
            Map<String, Set<String>> skuExposureFilters = getMultiSourceSkuFilters(processContext);
            if (!CollectionUtils.isEmpty(skuExposureFilters)) {
                int beforeSize = result.size();
                List<BasicRecallItem> filtered = new ArrayList<>(beforeSize);
                for (BasicRecallItem x : result) {
                    if (x.skipFilter(recallConfig) || x.subItemId() == null
                            || !filteredBySku(x.subItemId(), skuExposureFilters)) {
                        filtered.add(x);
                    }
                }
                result = filtered;
                stats.authorFilterCount += beforeSize - result.size();
            }
        }

        if (!CollectionUtils.isEmpty(filterExtFields)) {
            int beforeSize = result.size();
            result = filterByExtDataFields(processContext, result, filterExtFields);
            stats.authorFilterCount += beforeSize - result.size();
        }
        return result;
    }

    private static List<BasicRecallItem> filterByContext(List<BasicRecallItem> recallItems,
            ProcessContext processContext) {
        if (CollectionUtils.isEmpty(recallItems)) {
            return recallItems;
        }
        Map<String, Set<String>> contentFilters = getContextContentFilters(processContext);
        Map<String, Set<String>> authorFilters = getContextAuthorFilters(processContext);
        Map<String, Set<String>> skuFilters = getContextSkuFilters(processContext);
        return recallItems.stream().filter(t -> {
            if (filteredByContent(t.recallItemId(), contentFilters)) {
                return false;
            }
            if (filteredByContent(t.authorId(), authorFilters)) {
                return false;
            }
            if (filteredByContent(t.subItemId(), skuFilters)) {
                return false;
            }
            return true;
        }).collect(Collectors.toList());
    }

    private static boolean filteredBySku(String skuId, Map<String, Set<String>> filterValues) {
        return doFilter(skuId, filterValues);
    }

    private static boolean filteredByAuthor(String authorId, Map<String, Set<String>> filterValues) {
        return doFilter(authorId, filterValues);
    }

    private static boolean filteredByContent(String contentId, Map<String, Set<String>> filterValues) {
        return doFilter(contentId, filterValues);
    }

    private static boolean doFilter(String id, Map<String, Set<String>> filterValues) {
        if (filterValues == null) {
            return false;
        }
        for (Map.Entry<String, Set<String>> filters : filterValues.entrySet()) {
            if (filters.getValue().contains(id)) {
                return true;
            }
        }
        return false;
    }

    private static List<BasicRecallItem> filterByExtDataFields(ProcessContext processContext,
            List<BasicRecallItem> recallItems, Map<String, String> filterExtFields) {
        List<BasicRecallItem> filteredItems = recallItems;

        for (Map.Entry<String, String> item : filterExtFields.entrySet()) {
            String dimension = item.getKey();
            String field = item.getValue();
            if (field == null) {
                continue;
            }

            Set<String> filterValues = getExtFilters(processContext, dimension);
            if (CollectionUtils.isEmpty(filterValues)) {
                continue;
            }
            // 优化GC: 用for循环替代stream
            List<BasicRecallItem> temp = new ArrayList<>(filteredItems.size());
            for (BasicRecallItem x : filteredItems) {
                if (!matchExtField(x, field, filterValues)) {
                    temp.add(x);
                }
            }
            filteredItems = temp;
        }
        return filteredItems;
    }

    private static boolean matchExtField(BasicRecallItem item, String fieldName, Set<String> filterValues) {
        if (CollectionUtils.isEmpty(filterValues) || item == null || item.extData() == null) {
            return false;
        }
        Object extValue = item.extData().get(fieldName);
        if (extValue == null) {
            return false;
        }
        return resolveExtFieldValues(extValue).anyMatch(filterValues::contains);
    }

    private static Stream<String> resolveExtFieldValues(Object extValue) {
        Stream<String> valueStream;
        if (extValue instanceof Collection<?>) {
            valueStream = ((Collection<?>) extValue).stream().filter(Objects::nonNull).map(String::valueOf);
        }
        else if (extValue instanceof String) {
            String value = (String) extValue;
            valueStream = Arrays.stream(value.split("-"));
        }
        else if (extValue.getClass().isArray()) {
            int len = Array.getLength(extValue);
            List<String> values = new ArrayList<>(len);
            for (int i = 0; i < len; i++) {
                Object element = Array.get(extValue, i);
                if (element != null) {
                    values.add(String.valueOf(element));
                }
            }
            valueStream = values.stream();
        }
        else {
            valueStream = Stream.of(String.valueOf(extValue));
        }
        return valueStream.map(String::trim).filter(str -> !str.isEmpty());
    }

    public static Set<String> getContentFilters(ProcessContext processContext) {
        Map<String, ContextHolder<Object>> contextHolderMap = processContext.getContextData();
        Set<String> contentSet = new HashSet<>(64);
        if (contextHolderMap.containsKey(ConstantsConfig.EXPO_CONTENT_FILTER_LIST)) {
            Set<String> temp = (Set<String>) contextHolderMap.get(ConstantsConfig.EXPO_CONTENT_FILTER_LIST).getValue();
            if (temp != null) {
                contentSet.addAll(temp);
            }
        }
        if (contextHolderMap.containsKey(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)) {
            Map<String, Map<String, Set<String>>> multiDimFilters = (Map<String, Map<String, Set<String>>>) contextHolderMap
                .get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)
                .getValue();
            if (multiDimFilters != null) {
                Map<String, Set<String>> contentFilters = multiDimFilters.get("content");
                if (contentFilters != null) {
                    for (Set<String> filterSet : contentFilters.values()) {
                        if (filterSet != null) {
                            contentSet.addAll(filterSet);
                        }
                    }
                }
            }
        }
        return contentSet;
    }

    public static Map<String, Set<String>> getMultiSourceContentFilters(ProcessContext processContext) {
        Map<String, ContextHolder<Object>> contextHolderMap = processContext.getContextData();
        Map<String, Set<String>> multiFilters = new HashMap<>(4);
        if (contextHolderMap.containsKey(ConstantsConfig.EXPO_CONTENT_FILTER_LIST)) {
            Set<String> temp = (Set<String>) contextHolderMap.get(ConstantsConfig.EXPO_CONTENT_FILTER_LIST).getValue();
            if (temp != null) {
                multiFilters.put(ConstantsConfig.EXPO_CONTENT_FILTER_LIST, temp);
            }
        }
        Map<String, Set<String>> contentContextFilters = getContextContentFilters(processContext);
        if (contentContextFilters != null) {
            multiFilters.putAll(contentContextFilters);
        }
        return multiFilters;
    }

    public static Map<String, Set<String>> getContextContentFilters(ProcessContext processContext) {
        Map<String, ContextHolder<Object>> contextHolderMap = processContext.getContextData();
        if (contextHolderMap.containsKey(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)) {
            Map<String, Map<String, Set<String>>> multiDimFilters = (Map<String, Map<String, Set<String>>>) contextHolderMap
                .get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)
                .getValue();
            if (multiDimFilters != null) {
                return multiDimFilters.get("content");
            }
        }
        return null;
    }

    public static Set<String> getAuthorFilters(ProcessContext processContext) {
        Map<String, ContextHolder<Object>> contextHolderMap = processContext.getContextData();
        Set<String> authorSet = new HashSet<>(64);
        if (contextHolderMap.containsKey(ConstantsConfig.EXPO_AUTHOR_FILTER_LIST)) {
            Set<String> temp = (Set<String>) contextHolderMap.get(ConstantsConfig.EXPO_AUTHOR_FILTER_LIST).getValue();
            if (temp != null) {
                authorSet.addAll(temp);
            }
        }
        if (contextHolderMap.containsKey(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)) {
            Map<String, Map<String, Set<String>>> multiDimFilters = (Map<String, Map<String, Set<String>>>) contextHolderMap
                .get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)
                .getValue();
            if (multiDimFilters != null) {
                Map<String, Set<String>> authorFilters = multiDimFilters.get("author");
                if (authorFilters != null) {
                    for (Set<String> filterSet : authorFilters.values()) {
                        if (filterSet != null) {
                            authorSet.addAll(filterSet);
                        }
                    }
                }
            }
        }
        return authorSet;
    }

    public static Map<String, Set<String>> getMultiSourceAuthorFilters(ProcessContext processContext) {
        Map<String, ContextHolder<Object>> contextHolderMap = processContext.getContextData();
        Map<String, Set<String>> multiAuthorFilters = new HashMap<>(4);
        Map<String, Set<String>> contextAuthorFilters = getContextAuthorFilters(processContext);
        if (contextAuthorFilters != null) {
            multiAuthorFilters.putAll(contextAuthorFilters);
        }
        if (contextHolderMap.containsKey(ConstantsConfig.EXPO_AUTHOR_FILTER_LIST)) {
            Set<String> temp = (Set<String>) contextHolderMap.get(ConstantsConfig.EXPO_AUTHOR_FILTER_LIST).getValue();
            if (temp != null) {
                multiAuthorFilters.put(ConstantsConfig.EXPO_AUTHOR_FILTER_LIST, temp);
            }
        }
        return multiAuthorFilters;
    }

    public static Map<String, Set<String>> getContextAuthorFilters(ProcessContext processContext) {
        Map<String, ContextHolder<Object>> contextHolderMap = processContext.getContextData();
        if (contextHolderMap.containsKey(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)) {
            Map<String, Map<String, Set<String>>> multiDimFilters = (Map<String, Map<String, Set<String>>>) contextHolderMap
                .get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)
                .getValue();
            if (multiDimFilters != null) {
                return multiDimFilters.get("author");
            }
        }
        return null;
    }

    public static Set<String> getSkuFilters(ProcessContext processContext) {
        Map<String, ContextHolder<Object>> contextHolderMap = processContext.getContextData();
        if (contextHolderMap.containsKey(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)) {
            Map<String, Map<String, Set<String>>> multiDimFilters = (Map<String, Map<String, Set<String>>>) contextHolderMap
                .get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)
                .getValue();
            if (multiDimFilters != null) {
                Map<String, Set<String>> skuFilters = multiDimFilters.get("sku");
                if (skuFilters != null) {
                    Set<String> result = new HashSet<>(64);
                    for (Set<String> filterSet : skuFilters.values()) {
                        if (filterSet != null) {
                            result.addAll(filterSet);
                        }
                    }
                    return result;
                }
            }
        }
        return Collections.emptySet();
    }

    public static Map<String, Set<String>> getMultiSourceSkuFilters(ProcessContext processContext) {
        return getContextSkuFilters(processContext);
    }

    public static Map<String, Set<String>> getContextSkuFilters(ProcessContext processContext) {
        Map<String, ContextHolder<Object>> contextHolderMap = processContext.getContextData();
        if (contextHolderMap.containsKey(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)) {
            Map<String, Map<String, Set<String>>> multiDimFilters = (Map<String, Map<String, Set<String>>>) contextHolderMap
                .get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)
                .getValue();
            if (multiDimFilters != null) {
                return multiDimFilters.get("sku");
            }
        }
        return Collections.emptyMap();
    }

    public static Set<String> getTagFilters(ProcessContext processContext) {
        return getExtFilters(processContext, "tag");
    }

    public static Set<String> getExtFilters(ProcessContext processContext, String filterKey) {
        if (filterKey == null || processContext == null) {
            return Collections.emptySet();
        }
        Map<String, ContextHolder<Object>> contextHolderMap = processContext.getContextData();
        if (contextHolderMap.containsKey(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)) {
            Map<String, Map<String, Set<String>>> multiDimFilters = (Map<String, Map<String, Set<String>>>) contextHolderMap
                .get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)
                .getValue();
            // 优化GC: 用for循环替代stream.flatMap
            if (multiDimFilters != null) {
                Map<String, Set<String>> extFilters = multiDimFilters.get(filterKey);
                if (extFilters != null) {
                    Set<String> result = new HashSet<>();
                    for (Set<String> filterSet : extFilters.values()) {
                        if (filterSet != null) {
                            result.addAll(filterSet);
                        }
                    }
                    return result;
                }
            }
        }
        return Collections.emptySet();
    }

    public static Set<String> getCommonFilterSkuSet(ProcessContext processContext) {
        Map<String, ContextHolder<Object>> ctxData = processContext.getContextData();
        if (ctxData.containsKey(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)) {
            Map<String, Map<String, Set<String>>> multiFilters = (Map<String, Map<String, Set<String>>>) ctxData
                .get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY);
            return Opt16.ofNullable(multiFilters)
                .map(x -> x.get("sku"))
                .map(x -> x.get("commonFilter"))
                .orElse(Collections.emptySet());
        }
        return Collections.emptySet();
    }

    public static Set<String> getFixedLiveFilterSet(ProcessContext processContext) {
        Map<String, ContextHolder<Object>> ctxData = processContext.getContextData();
        if (ctxData.containsKey(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)) {
            Map<String, Map<String, Set<String>>> multiFilters = (Map<String, Map<String, Set<String>>>) ctxData
                .get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY);
            return Opt16.ofNullable(multiFilters)
                .map(x -> x.get("content"))
                .map(x -> x.get("fixedLiveIdSet"))
                .orElse(Collections.emptySet());
        }
        return Collections.emptySet();
    }

    public static Set<String> getLiveRealCommonFilter(ProcessContext processContext) {
        Map<String, ContextHolder<Object>> ctxData = processContext.getContextData();
        if (ctxData.containsKey(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY)) {
            Map<String, Map<String, Set<String>>> multiFilters = (Map<String, Map<String, Set<String>>>) ctxData
                .get(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY);
            return Opt16.ofNullable(multiFilters)
                .map(x -> x.get("content"))
                .map(x -> x.get("liveRealCommonFilter"))
                .orElse(Collections.emptySet());
        }
        return Collections.emptySet();
    }

    public static void expose(ProcessContext processContext, String tableName, List<String> items, Cluster client) {
        if (CollectionUtils.isEmpty(items)) {
            return;
        }

        ProcessContext.Request request = processContext.getRequest();
        String requestId = request.getRequestId();
        String bizId = request.getBizId();
        String uuid = request.getUuid();
        String jimKey = tableName + StringPool.AT + bizId + StringPool.AT + uuid;

        // 不需要等待写
        CompletableFuture.runAsync(() -> {
            try {
                List<ExpoItem> exposedItems = Optional
                    .ofNullable((List<ExpoItem>) processContext.getValueContextData(requestId + jimKey))
                    .orElseGet(ArrayList::new);

                long curTs = System.currentTimeMillis();
                List<ExpoItem> newItems = items.stream()
                    .map(id -> new ExpoItem(id, curTs))
                    .collect(Collectors.toList());

                exposedItems.addAll(newItems);
                writeData(exposedItems, jimKey, uuid, client);
            }
            catch (Exception e) {
                log.error("write fake exposure failed", e);
            }
        });
    }

    private static void writeData(List<ExpoItem> exposedItems, String jimKey, String uuid, Cluster client) {
        if (CollectionUtils.isEmpty(exposedItems)) {
            return;
        }
        client.sAdd(jimKey, exposedItems.stream().map(ExpoItem::serialize).distinct().toArray(String[]::new));
        client.expire(uuid, 1440, TimeUnit.MINUTES);
    }

    @Data
    public static class ExposureFilterStats {

        private int contentFilterContext;

        private int contentFilterCount;

        private int skuFilterCount;

        private int authorFilterCount;

        private int extFieldFilterCount;

    }

}
