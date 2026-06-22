package com.jd.gie.content.recall.basic.operator.processor;

import com.github.benmanes.caffeine.cache.Cache;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.model.ESDataSourceConfig;
import com.jd.gie.content.recall.basic.model.ESRecallConfig;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.es.BasicRecallDataSourceFactory;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.cache.CacheManager;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.elasticsearch.action.get.GetResponse;
import org.elasticsearch.action.get.MultiGetItemResponse;
import org.elasticsearch.action.get.MultiGetRequest;
import org.elasticsearch.action.get.MultiGetResponse;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.core.TimeValue;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.search.fetch.subphase.FetchSourceContext;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;
import static com.jd.gie.biz.BasicRecallFieldNameEnums.brSkuType;

@Slf4j
@Data
@EqualsAndHashCode(callSuper = true)
public class ESItemAttrProcessor extends CommonESRecallProcessor {

    private static final String INDEX_NAME_ALIAS = "index_name";

    private static final String ID_FIELD_NAME = "idFieldName";

    private static final String ID_FIELD_NAME_ALIAS = "id_field_name";

    private static final String ITEM_ID_SOURCE_FIELD = "itemIdSourceField";

    private static final String ITEM_ID_SOURCE_FIELD_ALIAS = "item_id_source_field";

    private static final String ES_BATCH_SIZE = "esBatchSize";

    private static final String ES_BATCH_SIZE_ALIAS = "es_batch_size";

    private static final String ES_RETURN_COUNT = "esReturnCount";

    private static final String ES_RETURN_COUNT_ALIAS = "es_return_count";

    private static final String DEFAULT_VALUE = "defaultValue";

    private static final String FIELD_CACHE_CONFIG = "fieldCacheConfig";

    private static final String FIELD_CACHE_CONFIG_ALIAS = "field_cache_config";

    private static final String FIELD_CACHE_ENABLED = "enabled";

    private static final String FIELD_CACHE_ENABLE = "enable";

    private static final String FIELD_CACHE_NAME_SUFFIX = "_es_item_attr_field_cache";

    private static final String DELETE_DEFAULT_VALUE = "delete";

    private static final int DEFAULT_BATCH_SIZE = 200;

    private static final long DEFAULT_FIELD_CACHE_EXPIRE_AFTER_WRITE = 10L;

    private static final long DEFAULT_FIELD_CACHE_MAXIMUM_SIZE = 1000L;

    private static final int DEFAULT_FIELD_CACHE_INITIAL_CAPACITY = 1000;

    private static final String DEFAULT_ITEM_ID_SOURCE_FIELD = "recallItemId";

    private String idFieldName;

    private String itemIdSourceField = DEFAULT_ITEM_ID_SOURCE_FIELD;

    private int esBatchSize = DEFAULT_BATCH_SIZE;

    private int esReturnCount = -1;

    private Map<String, Object> defaultValueConfig = Collections.emptyMap();

    private boolean fieldCacheEnabled = true;

    private Cache<String, FieldCacheValue> fieldValueCache;

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig commonRecallConfig) {
        Object config = super.doInitProcessorConfig(processorConfig, commonRecallConfig);
        ESRecallConfig recallConfig = getRecallConfig();

        recallConfig.setIndexName(getString(processorConfig, ConstantsConfig.ES_INDEX_NAME, INDEX_NAME_ALIAS,
                recallConfig.getIndexName()));
        idFieldName = getString(processorConfig, ID_FIELD_NAME, ID_FIELD_NAME_ALIAS,
                firstNonBlank(recallConfig.getTriggerParamName(), recallConfig.getPkField()));
        itemIdSourceField = getString(processorConfig, ITEM_ID_SOURCE_FIELD, ITEM_ID_SOURCE_FIELD_ALIAS,
                DEFAULT_ITEM_ID_SOURCE_FIELD);
        esBatchSize = getInt(processorConfig, ES_BATCH_SIZE, ES_BATCH_SIZE_ALIAS, DEFAULT_BATCH_SIZE);
        if (esBatchSize <= 0) {
            esBatchSize = DEFAULT_BATCH_SIZE;
        }
        esReturnCount = getInt(processorConfig, ES_RETURN_COUNT, ES_RETURN_COUNT_ALIAS, -1);
        Object defaultValue = processorConfig.get(DEFAULT_VALUE);
        if (defaultValue instanceof Map) {
            defaultValueConfig = (Map<String, Object>) defaultValue;
        }
        initFieldCache(processorConfig);

        recallConfig.setTriggerParamName(idFieldName);
        if (StringUtils.isBlank(recallConfig.getPkField())) {
            recallConfig.setPkField(idFieldName);
        }
        return config;
    }

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(MaterialItems.class);
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    public int doProcess() {
        checkRequiredConfig();
        MaterialItems items = getAnonymousInput(MaterialItems.class, 0);
        if (items == null || CollectionUtils.isEmpty(items.data())) {
            LogUtil.info("input is empty");
            return 0;
        }

        Map<String, List<BasicRecallItem>> itemMap = buildItemMap(items);
        Set<String> foundIds = new HashSet<>();
        Set<String> failedIds = new HashSet<>();
        Set<BasicRecallItem> deletedItems = new HashSet<>();
        if (!itemMap.isEmpty()) {
            List<String> ids = new ArrayList<>(itemMap.keySet());
            for (int start = 0; start < ids.size(); start += esBatchSize) {
                int end = Math.min(start + esBatchSize, ids.size());
                List<String> batchIds = ids.subList(start, end);
                queryAndPatchOneBatch(itemMap, batchIds, foundIds, failedIds, deletedItems);
            }
            applyMissingDocDefaults(itemMap, foundIds, failedIds, deletedItems);
        }
        MaterialItems outputItems = filterDeletedItems(items, deletedItems);
        emitOutputData(outputItems, 0, MaterialItems.class, outputItems.getOutputCount());
        return 0;
    }

    private Map<String, List<BasicRecallItem>> buildItemMap(MaterialItems items) {
        Map<String, List<BasicRecallItem>> itemMap = new HashMap<>();
        items.data().forEach(doc -> {
            BasicRecallItem item = doc.getFieldValue(brBasicRecallItem);
            String itemId = extractItemId(item);
            if (StringUtils.isNotBlank(itemId)) {
                itemMap.computeIfAbsent(itemId, key -> new ArrayList<>()).add(item);
            }
        });
        return itemMap;
    }

    private String extractItemId(BasicRecallItem item) {
        if (item == null) {
            return null;
        }
        Object value = item.getFieldValue(itemIdSourceField);
        return value == null ? null : String.valueOf(value);
    }

    private RestHighLevelClient getEsClient() {
        Opt16<ESDataSourceConfig> esConfigOpt = JsonUtils.getObjectFromGlobal(
                RecConfigManager.getInstance().getGlobalConfig(), getRecallConfig().getDataSource(),
                ESDataSourceConfig.class);
        if (!esConfigOpt.isPresent()) {
            throw new RuntimeException("failed to get es config, dataSource:" + getRecallConfig().getDataSource());
        }
        return BasicRecallDataSourceFactory.getDataSourceClient(BasicRecallDataSourceType.ES, esConfigOpt.get());
    }

    private void queryAndPatchOneBatch(Map<String, List<BasicRecallItem>> itemMap, List<String> ids,
            Set<String> foundIds, Set<String> failedIds, Set<BasicRecallItem> deletedItems) {
        List<String> idsToFetch = patchCachedIds(itemMap, ids, foundIds, deletedItems);
        if (CollectionUtils.isEmpty(idsToFetch)) {
            return;
        }
        RestHighLevelClient client = getEsClient();
        if (isDocIdFieldName(idFieldName)) {
            mgetAndPatchOneBatch(client, itemMap, idsToFetch, foundIds, failedIds, deletedItems);
            return;
        }
        if (!searchAndPatchOneBatch(client, itemMap, idsToFetch, foundIds, deletedItems)) {
            failedIds.addAll(idsToFetch);
        }
    }

    private boolean searchAndPatchOneBatch(RestHighLevelClient client, Map<String, List<BasicRecallItem>> itemMap,
            List<String> ids, Set<String> foundIds, Set<BasicRecallItem> deletedItems) {
        if (CollectionUtils.isEmpty(ids)) {
            return true;
        }
        SearchRequest request = buildSearchRequest(ids);
        try {
            request.allowPartialSearchResults(true);
            SearchResponse response = client.search(request, RequestOptions.DEFAULT);
            if (response == null || response.getHits() == null || response.getHits().getHits() == null) {
                return false;
            }
            Set<String> patchedIds = new LinkedHashSet<>();
            for (SearchHit hit : response.getHits().getHits()) {
                Map<String, Object> source = hit.getSourceAsMap();
                if (source == null) {
                    continue;
                }
                String id = firstString(toStringList(source.get(idFieldName)));
                if (StringUtils.isBlank(id)) {
                    id = hit.getId();
                }
                if (!patchedIds.add(id)) {
                    continue;
                }
                List<BasicRecallItem> targetItems = itemMap.get(id);
                if (CollectionUtils.isEmpty(targetItems)) {
                    continue;
                }
                foundIds.add(id);
                targetItems.forEach(item -> {
                    if (!patchItem(item, source)) {
                        deletedItems.add(item);
                    }
                });
                cacheSourceFields(id, source);
            }
            cacheMissingFields(ids.stream().filter(id -> !patchedIds.contains(id)).collect(Collectors.toList()));
            return true;
        }
        catch (Exception e) {
            LogUtil.error("es item attr request failed, request:{}", request, e);
            return false;
        }
    }

    private void mgetAndPatchOneBatch(RestHighLevelClient client, Map<String, List<BasicRecallItem>> itemMap,
            List<String> ids, Set<String> foundIds, Set<String> failedIds, Set<BasicRecallItem> deletedItems) {
        if (CollectionUtils.isEmpty(ids)) {
            return;
        }
        MultiGetRequest request = buildMultiGetRequest(ids);
        try {
            MultiGetResponse response = client.mget(request, RequestOptions.DEFAULT);
            if (response == null) {
                failedIds.addAll(ids);
                return;
            }
            Set<String> responseIds = new HashSet<>();
            Set<String> missingIds = new HashSet<>();
            for (MultiGetItemResponse itemResponse : response) {
                if (itemResponse == null) {
                    continue;
                }
                String id = itemResponse.getId();
                if (StringUtils.isBlank(id)) {
                    continue;
                }
                responseIds.add(id);
                if (itemResponse.isFailed()) {
                    failedIds.add(id);
                    continue;
                }
                GetResponse getResponse = itemResponse.getResponse();
                if (getResponse == null) {
                    failedIds.add(id);
                    continue;
                }
                if (!getResponse.isExists()) {
                    missingIds.add(id);
                    continue;
                }
                Map<String, Object> responseSource = getResponse.getSourceAsMap();
                Map<String, Object> source = responseSource == null ? Collections.emptyMap() : responseSource;
                String targetId = StringUtils.isBlank(getResponse.getId()) ? id : getResponse.getId();
                List<BasicRecallItem> targetItems = itemMap.get(targetId);
                if (CollectionUtils.isEmpty(targetItems)) {
                    continue;
                }
                foundIds.add(targetId);
                targetItems.forEach(item -> {
                    if (!patchItem(item, source)) {
                        deletedItems.add(item);
                    }
                });
                cacheSourceFields(targetId, source);
            }
            ids.stream().filter(id -> !responseIds.contains(id)).forEach(failedIds::add);
            cacheMissingFields(missingIds);
        }
        catch (Exception e) {
            LogUtil.error("es item attr mget request failed, request:{}", request, e);
            failedIds.addAll(ids);
        }
    }

    private List<String> patchCachedIds(Map<String, List<BasicRecallItem>> itemMap, List<String> ids,
            Set<String> foundIds, Set<BasicRecallItem> deletedItems) {
        if (!isFieldCacheAvailable() || CollectionUtils.isEmpty(ids)) {
            return ids;
        }
        List<String> idsToFetch = new ArrayList<>();
        for (String id : ids) {
            Map<String, Object> cachedSource = buildCachedSource(id);
            if (cachedSource == null) {
                idsToFetch.add(id);
                continue;
            }
            List<BasicRecallItem> targetItems = itemMap.get(id);
            if (CollectionUtils.isEmpty(targetItems)) {
                continue;
            }
            foundIds.add(id);
            targetItems.forEach(item -> {
                if (!patchItem(item, cachedSource)) {
                    deletedItems.add(item);
                }
            });
        }
        return idsToFetch;
    }

    private Map<String, Object> buildCachedSource(String id) {
        List<Map.Entry<String, String>> mappings = validFieldMappings();
        if (CollectionUtils.isEmpty(mappings)) {
            return null;
        }
        Map<String, Object> source = new HashMap<>();
        for (Map.Entry<String, String> entry : mappings) {
            FieldCacheValue value = fieldValueCache
                .getIfPresent(buildFieldCacheKey(entry.getKey(), entry.getValue(), id));
            if (value == null) {
                return null;
            }
            if (value.isPresent()) {
                source.put(entry.getKey(), value.getValue());
            }
        }
        return source;
    }

    private void cacheSourceFields(String id, Map<String, Object> source) {
        if (!isFieldCacheAvailable() || StringUtils.isBlank(id)) {
            return;
        }
        for (Map.Entry<String, String> entry : validFieldMappings()) {
            String esField = entry.getKey();
            Object value = source.get(esField);
            FieldCacheValue cacheValue = source.containsKey(esField) && !isMissingValue(value)
                    ? FieldCacheValue.present(value) : FieldCacheValue.missing();
            fieldValueCache.put(buildFieldCacheKey(esField, entry.getValue(), id), cacheValue);
        }
    }

    private void cacheMissingFields(Collection<String> ids) {
        if (!isFieldCacheAvailable() || CollectionUtils.isEmpty(ids)) {
            return;
        }
        List<Map.Entry<String, String>> mappings = validFieldMappings();
        for (String id : ids) {
            if (StringUtils.isBlank(id)) {
                continue;
            }
            for (Map.Entry<String, String> entry : mappings) {
                fieldValueCache.put(buildFieldCacheKey(entry.getKey(), entry.getValue(), id),
                        FieldCacheValue.missing());
            }
        }
    }

    String buildFieldCacheKey(String esField, String targetField, String id) {
        return esField + "_" + targetField + "_" + id;
    }

    private List<Map.Entry<String, String>> validFieldMappings() {
        Map<String, String> fieldMapping = getRecallConfig().getFieldMapping();
        if (fieldMapping == null || fieldMapping.isEmpty()) {
            return Collections.emptyList();
        }
        return fieldMapping.entrySet()
            .stream()
            .filter(entry -> StringUtils.isNotBlank(entry.getKey()) && StringUtils.isNotBlank(entry.getValue()))
            .collect(Collectors.toList());
    }

    private boolean isFieldCacheAvailable() {
        return fieldCacheEnabled && fieldValueCache != null && !CollectionUtils.isEmpty(validFieldMappings());
    }

    private void applyMissingDocDefaults(Map<String, List<BasicRecallItem>> itemMap, Set<String> foundIds,
            Set<String> failedIds, Set<BasicRecallItem> deletedItems) {
        itemMap.forEach((id, items) -> {
            if (foundIds.contains(id) || failedIds.contains(id)) {
                return;
            }
            items.forEach(item -> {
                if (!patchItem(item, Collections.emptyMap())) {
                    deletedItems.add(item);
                }
            });
        });
    }

    private MaterialItems filterDeletedItems(MaterialItems items, Set<BasicRecallItem> deletedItems) {
        if (CollectionUtils.isEmpty(deletedItems)) {
            return items;
        }
        List<SimpleDoc> outputData = items.data()
            .stream()
            .filter(doc -> !deletedItems.contains(doc.<BasicRecallItem>getFieldValue(brBasicRecallItem)))
            .collect(Collectors.toList());
        return new MaterialItems(outputData);
    }

    SearchRequest buildSearchRequest(List<String> ids) {
        SearchSourceBuilder sourceBuilder = new SearchSourceBuilder();
        sourceBuilder.fetchSource(requestSourceFields(), new String[] {});
        BoolQueryBuilder queryBuilder = QueryBuilders.boolQuery().filter(QueryBuilders.termsQuery(idFieldName, ids));
        sourceBuilder.query(queryBuilder);
        sourceBuilder.size(resolveReturnCount(ids.size()));
        if (getRecallConfig().getTimeout() > 0) {
            sourceBuilder.timeout(new TimeValue(getRecallConfig().getTimeout()));
        }
        LogUtil.debug("es item attr search request={}", sourceBuilder);
        return new SearchRequest(getRecallConfig().getIndexName()).source(sourceBuilder);
    }

    MultiGetRequest buildMultiGetRequest(List<String> ids) {
        MultiGetRequest request = new MultiGetRequest();
        String[] sourceFields = requestSourceFields();
        for (String id : ids) {
            if (StringUtils.isBlank(id)) {
                continue;
            }
            request.add(new MultiGetRequest.Item(getRecallConfig().getIndexName(), id)
                .fetchSourceContext(new FetchSourceContext(true, sourceFields, null))
                .routing(id));
        }
        LogUtil.debug("es item attr mget request={}", request);
        return request;
    }

    boolean isDocIdFieldName(String fieldName) {
        if (StringUtils.isBlank(fieldName)) {
            return false;
        }
        String normalizedFieldName = fieldName.trim();
        return "_id".equals(normalizedFieldName) || "doc_id".equalsIgnoreCase(normalizedFieldName)
                || "docId".equalsIgnoreCase(normalizedFieldName);
    }

    private String[] requestSourceFields() {
        LinkedHashSet<String> fields = new LinkedHashSet<>();
        if (CollectionUtils.isNotEmpty(getRecallConfig().getSourceIncludes())) {
            fields.addAll(getRecallConfig().getSourceIncludes());
        }
        addIfNotBlank(fields, idFieldName);
        if (getRecallConfig().getFieldMapping() != null) {
            getRecallConfig().getFieldMapping().keySet().forEach(field -> addIfNotBlank(fields, field));
        }
        return fields.toArray(new String[0]);
    }

    private boolean patchItem(BasicRecallItem item, Map<String, Object> source) {
        Map<String, String> fieldMapping = getRecallConfig().getFieldMapping();
        if (fieldMapping == null || fieldMapping.isEmpty()) {
            return true;
        }
        for (Map.Entry<String, String> entry : fieldMapping.entrySet()) {
            String esField = entry.getKey();
            String targetField = entry.getValue();
            if (StringUtils.isBlank(esField) || StringUtils.isBlank(targetField) || !source.containsKey(esField)) {
                if (!applyDefaultValue(item, targetField)) {
                    return false;
                }
                continue;
            }
            Object value = source.get(esField);
            if (isMissingValue(value)) {
                if (!applyDefaultValue(item, targetField)) {
                    return false;
                }
                continue;
            }
            applyMappedValue(item, targetField, value);
        }
        return true;
    }

    private boolean applyDefaultValue(BasicRecallItem item, String targetField) {
        if (defaultValueConfig == null || !defaultValueConfig.containsKey(targetField)) {
            return true;
        }
        Object defaultValue = defaultValueConfig.get(targetField);
        if (isDeleteDefaultValue(defaultValue)) {
            return false;
        }
        applyMappedValue(item, targetField, defaultValue);
        return true;
    }

    private boolean isDeleteDefaultValue(Object defaultValue) {
        return defaultValue instanceof String && DELETE_DEFAULT_VALUE.equalsIgnoreCase((String) defaultValue);
    }

    private boolean isMissingValue(Object value) {
        return value == null || toStringList(value).isEmpty();
    }

    private void applyMappedValue(BasicRecallItem item, String targetField, Object value) {
        if (value == null) {
            return;
        }
        String normalizedField = targetField.trim();
        String firstValue = firstString(toStringList(value));
        switch (normalizedField) {
            case "brSkuId":
            case "brSubItemId":
            case "subItemId":
            case "skuId":
            case "sku":
                item.subItemId(firstValue);
                refreshRecallItemKey(item);
                break;
            case "brAuthorId":
            case "brAutohrId":
            case "authorId":
                item.authorId(firstValue);
                break;
            case "brItemId":
            case "recallItemId":
                item.recallItemId(firstValue);
                refreshRecallItemKey(item);
                break;
            case "brSkuType":
                item.setFieldValue(brSkuType, firstValue);
                break;
            case "brValueScore":
            case "valueScore":
                item.valueScore(parseDouble(value));
                break;
            case "brMatchScore":
            case "matchScore":
                item.matchScore(parseDouble(value));
                break;
            case "type":
                item.type(parseInteger(value));
                break;
            case "matchPriority":
                item.matchPriority(parseInteger(value));
                break;
            case "status":
            case "poolId":
            case "matchName":
            case "recallItemKey":
                item.setFieldValue(normalizedField, firstValue);
                break;
            default:
                item.extData().put(normalizedField, value);
                break;
        }
    }

    private void refreshRecallItemKey(BasicRecallItem item) {
        if (StringUtils.isBlank(item.recallItemId())) {
            return;
        }
        if (StringUtils.isBlank(item.subItemId())) {
            item.recallItemKey(item.recallItemId());
        }
        else {
            item.recallItemKey(item.recallItemId() + "_" + item.subItemId());
        }
    }

    private Integer parseInteger(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        String firstValue = firstString(toStringList(value));
        if (StringUtils.isBlank(firstValue)) {
            return null;
        }
        return Integer.valueOf(firstValue);
    }

    private Double parseDouble(Object value) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        String firstValue = firstString(toStringList(value));
        if (StringUtils.isBlank(firstValue)) {
            return null;
        }
        return Double.valueOf(firstValue);
    }

    private int resolveReturnCount(int idCount) {
        if (esReturnCount > 0) {
            return esReturnCount;
        }
        return Math.max(1, idCount);
    }

    private List<String> toStringList(Object value) {
        if (value == null) {
            return new ArrayList<>();
        }
        if (value instanceof Collection<?>) {
            return ((Collection<?>) value).stream()
                .filter(Objects::nonNull)
                .flatMap(x -> toStringList(x).stream())
                .collect(Collectors.toList());
        }
        if (value.getClass().isArray()) {
            List<String> values = new ArrayList<>();
            int length = Array.getLength(value);
            for (int i = 0; i < length; i++) {
                values.addAll(toStringList(Array.get(value, i)));
            }
            return values;
        }
        String strValue = String.valueOf(value).trim();
        if (strValue.isEmpty()) {
            return new ArrayList<>();
        }
        return Arrays.stream(strValue.split(","))
            .map(String::trim)
            .filter(StringUtils::isNotBlank)
            .collect(Collectors.toList());
    }

    private String firstString(List<String> values) {
        return CollectionUtils.isEmpty(values) ? null : values.get(0);
    }

    private String firstNonBlank(String first, String second) {
        return StringUtils.isNotBlank(first) ? first : second;
    }

    private void addIfNotBlank(Collection<String> values, String value) {
        if (StringUtils.isNotBlank(value)) {
            values.add(value);
        }
    }

    private void initFieldCache(Map<String, Object> processorConfig) {
        CacheManager.CacheConfig cacheConfig = defaultFieldCacheConfig();
        Object configValue = getConfigValue(processorConfig, FIELD_CACHE_CONFIG, FIELD_CACHE_CONFIG_ALIAS);
        fieldCacheEnabled = true;
        if (configValue instanceof Map<?, ?>) {
            Map<String, Object> configMap = (Map<String, Object>) configValue;
            fieldCacheEnabled = getBoolean(configMap, FIELD_CACHE_ENABLED, FIELD_CACHE_ENABLE, true);
            cacheConfig = buildFieldCacheConfig(configMap);
        }
        else if (configValue != null) {
            fieldCacheEnabled = parseBoolean(configValue, true);
        }
        if (!fieldCacheEnabled) {
            fieldValueCache = null;
            return;
        }
        fieldValueCache = CacheManager.getInstance().getCache(cacheConfig);
    }

    CacheManager.CacheConfig buildFieldCacheConfig(Map<String, Object> configMap) {
        CacheManager.CacheConfig cacheConfig = defaultFieldCacheConfig();
        if (configMap == null) {
            return cacheConfig;
        }
        String cacheName = getString(configMap, "cacheName", "cache_name", cacheConfig.getCacheName());
        cacheConfig.setCacheName(cacheName);
        cacheConfig.setExpireAfterWrite(
                getLong(configMap, "expireAfterWrite", "expire_after_write", DEFAULT_FIELD_CACHE_EXPIRE_AFTER_WRITE));
        cacheConfig.setMaximumSize(getLong(configMap, "maximumSize", "maximum_size", DEFAULT_FIELD_CACHE_MAXIMUM_SIZE));
        cacheConfig.setInitialCapacity(
                getInt(configMap, "initialCapacity", "initial_capacity", DEFAULT_FIELD_CACHE_INITIAL_CAPACITY));
        Object softValues = getConfigValue(configMap, "softValues", "soft_values");
        if (softValues != null) {
            cacheConfig.setSoftValues(parseBoolean(softValues, cacheConfig.isSoftValues()));
        }
        Object timeUnit = getConfigValue(configMap, "timeUnit", "time_unit");
        if (timeUnit != null) {
            cacheConfig.setTimeUnit(parseTimeUnit(timeUnit, TimeUnit.MINUTES));
        }
        return cacheConfig;
    }

    CacheManager.CacheConfig defaultFieldCacheConfig() {
        CacheManager.CacheConfig cacheConfig = new CacheManager.CacheConfig();
        cacheConfig.setCacheName(defaultFieldCacheName());
        cacheConfig.setExpireAfterWrite(DEFAULT_FIELD_CACHE_EXPIRE_AFTER_WRITE);
        cacheConfig.setMaximumSize(DEFAULT_FIELD_CACHE_MAXIMUM_SIZE);
        cacheConfig.setInitialCapacity(DEFAULT_FIELD_CACHE_INITIAL_CAPACITY);
        cacheConfig.setTimeUnit(TimeUnit.MINUTES);
        cacheConfig.setSoftValues(false);
        return cacheConfig;
    }

    private String defaultFieldCacheName() {
        String nodeName = vertex == null || StringUtils.isBlank(vertex.getName()) ? getClass().getSimpleName()
                : vertex.getName();
        return nodeName + FIELD_CACHE_NAME_SUFFIX;
    }

    private void checkRequiredConfig() {
        if (StringUtils.isBlank(getRecallConfig().getDataSource())) {
            throw new RuntimeException(this.getClass().getSimpleName() + " lack dataSource");
        }
        if (StringUtils.isBlank(getRecallConfig().getIndexName())) {
            throw new RuntimeException(this.getClass().getSimpleName() + " lack indexName");
        }
        if (StringUtils.isBlank(idFieldName)) {
            throw new RuntimeException(this.getClass().getSimpleName() + " lack idFieldName");
        }
    }

    private Object getConfigValue(Map<String, Object> config, String key, String alias) {
        Object value = config.get(key);
        if (value == null && alias != null) {
            value = config.get(alias);
        }
        return value;
    }

    private String getString(Map<String, Object> config, String key, String alias, String defaultValue) {
        Object value = getConfigValue(config, key, alias);
        return value == null ? defaultValue : String.valueOf(value);
    }

    private boolean getBoolean(Map<String, Object> config, String key, String alias, boolean defaultValue) {
        Object value = getConfigValue(config, key, alias);
        return value == null ? defaultValue : parseBoolean(value, defaultValue);
    }

    private int getInt(Map<String, Object> config, String key, String alias, int defaultValue) {
        Object value = getConfigValue(config, key, alias);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        }
        catch (Exception e) {
            return defaultValue;
        }
    }

    private long getLong(Map<String, Object> config, String key, String alias, long defaultValue) {
        Object value = getConfigValue(config, key, alias);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        }
        catch (Exception e) {
            return defaultValue;
        }
    }

    private boolean parseBoolean(Object value, boolean defaultValue) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value == null) {
            return defaultValue;
        }
        String strValue = String.valueOf(value);
        if (StringUtils.isBlank(strValue)) {
            return defaultValue;
        }
        return Boolean.parseBoolean(strValue);
    }

    private TimeUnit parseTimeUnit(Object value, TimeUnit defaultValue) {
        if (value instanceof TimeUnit) {
            return (TimeUnit) value;
        }
        if (value == null) {
            return defaultValue;
        }
        try {
            return TimeUnit.valueOf(String.valueOf(value).trim().toUpperCase());
        }
        catch (Exception e) {
            return defaultValue;
        }
    }

    @Data
    private static class FieldCacheValue {

        private final boolean present;

        private final Object value;

        private static FieldCacheValue present(Object value) {
            return new FieldCacheValue(true, value);
        }

        private static FieldCacheValue missing() {
            return new FieldCacheValue(false, null);
        }

    }

}
