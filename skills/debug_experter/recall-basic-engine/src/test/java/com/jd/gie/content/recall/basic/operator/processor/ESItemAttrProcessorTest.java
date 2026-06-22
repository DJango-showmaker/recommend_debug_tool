package com.jd.gie.content.recall.basic.operator.processor;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.framework.common.cache.CacheManager;
import org.elasticsearch.action.get.GetResponse;
import org.elasticsearch.action.get.MultiGetItemResponse;
import org.elasticsearch.action.get.MultiGetRequest;
import org.elasticsearch.action.get.MultiGetResponse;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.common.bytes.BytesArray;
import org.elasticsearch.index.get.GetResult;
import org.junit.Assert;
import org.junit.Test;
import org.mockito.Mockito;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

public class ESItemAttrProcessorTest {

    @Test
    public void defaultFieldCacheConfigUsesSmallTenMinuteCache() {
        ESItemAttrProcessor processor = newProcessor(defaultMapping());

        CacheManager.CacheConfig config = processor.defaultFieldCacheConfig();

        Assert.assertEquals("ESItemAttrProcessor_es_item_attr_field_cache", config.getCacheName());
        Assert.assertEquals(10L, config.getExpireAfterWrite());
        Assert.assertEquals(1000L, config.getMaximumSize());
        Assert.assertEquals(1000, config.getInitialCapacity());
        Assert.assertEquals(TimeUnit.MINUTES, config.getTimeUnit());
        Assert.assertFalse(config.isSoftValues());
    }

    @Test
    public void customFieldCacheConfigOverridesDefaults() {
        ESItemAttrProcessor processor = newProcessor(defaultMapping());
        Map<String, Object> configMap = new HashMap<>();
        configMap.put("cacheName", "custom_es_attr");
        configMap.put("expireAfterWrite", 3);
        configMap.put("maximumSize", 22);
        configMap.put("initialCapacity", 11);
        configMap.put("softValues", true);
        configMap.put("timeUnit", "SECONDS");

        CacheManager.CacheConfig config = processor.buildFieldCacheConfig(configMap);

        Assert.assertEquals("custom_es_attr", config.getCacheName());
        Assert.assertEquals(3L, config.getExpireAfterWrite());
        Assert.assertEquals(22L, config.getMaximumSize());
        Assert.assertEquals(11, config.getInitialCapacity());
        Assert.assertEquals(TimeUnit.SECONDS, config.getTimeUnit());
        Assert.assertTrue(config.isSoftValues());
    }

    @Test
    public void buildsFieldCacheKeyAndDetectsDocIdFields() {
        ESItemAttrProcessor processor = newProcessor(defaultMapping());

        Assert.assertEquals("sku_id_brSkuId_123", processor.buildFieldCacheKey("sku_id", "brSkuId", "123"));
        Assert.assertTrue(processor.isDocIdFieldName("_id"));
        Assert.assertTrue(processor.isDocIdFieldName("doc_id"));
        Assert.assertTrue(processor.isDocIdFieldName("docId"));
        Assert.assertFalse(processor.isDocIdFieldName("live_id"));
    }

    @Test
    public void buildsMgetRequestWithRoutingAndSourceFields() {
        Map<String, String> mapping = defaultMapping();
        ESItemAttrProcessor processor = newProcessor(mapping);
        processor.setIdFieldName("_id");
        processor.getRecallConfig().setSourceIncludes(Collections.singletonList("cover"));

        MultiGetRequest request = processor.buildMultiGetRequest(Arrays.asList("1", "2"));

        Assert.assertEquals(2, request.getItems().size());
        MultiGetRequest.Item firstItem = request.getItems().get(0);
        Assert.assertEquals("item-index", firstItem.index());
        Assert.assertEquals("1", firstItem.id());
        Assert.assertEquals("1", firstItem.routing());
        Assert.assertTrue(firstItem.fetchSourceContext().fetchSource());
        List<String> includes = Arrays.asList(firstItem.fetchSourceContext().includes());
        Assert.assertTrue(includes.contains("cover"));
        Assert.assertTrue(includes.contains("_id"));
        Assert.assertTrue(includes.contains("sku_id"));
        Assert.assertTrue(includes.contains("title"));
    }

    @Test
    public void searchRequestStillUsesTermsQueryAndReturnCount() {
        ESItemAttrProcessor processor = newProcessor(defaultMapping());
        processor.setIdFieldName("live_id");
        processor.setEsReturnCount(5);

        SearchRequest request = processor.buildSearchRequest(Arrays.asList("1", "2"));

        Assert.assertEquals("item-index", request.indices()[0]);
        Assert.assertEquals(5, request.source().size());
        String query = request.source().query().toString();
        Assert.assertTrue(query.contains("live_id"));
        Assert.assertTrue(query.contains("1"));
        Assert.assertTrue(query.contains("2"));
    }

    @Test
    public void cachedFieldValuesPatchItemsWithoutFetching() throws Exception {
        ESItemAttrProcessor processor = newProcessor(defaultMapping());
        installLocalCache(processor);
        Map<String, Object> source = new HashMap<>();
        source.put("sku_id", "sku-1");
        source.put("title", "hello");
        invoke(processor, "cacheSourceFields", new Class[] { String.class, Map.class }, "1", source);

        BasicRecallItem item = new BasicRecallItem();
        item.recallItemId("1");
        Map<String, List<BasicRecallItem>> itemMap = singletonItemMap("1", item);
        Set<String> foundIds = new HashSet<>();
        Set<BasicRecallItem> deletedItems = new HashSet<>();

        List<String> idsToFetch = invoke(processor, "patchCachedIds",
                new Class[] { Map.class, List.class, Set.class, Set.class }, itemMap, Collections.singletonList("1"),
                foundIds, deletedItems);

        Assert.assertTrue(idsToFetch.isEmpty());
        Assert.assertTrue(foundIds.contains("1"));
        Assert.assertTrue(deletedItems.isEmpty());
        Assert.assertEquals("sku-1", item.subItemId());
        Assert.assertEquals("1_sku-1", item.recallItemKey());
        Assert.assertEquals("hello", item.extData().get("title"));
    }

    @Test
    public void cachedMissingValueAppliesDefaultAndDelete() throws Exception {
        Map<String, String> mapping = new LinkedHashMap<>();
        mapping.put("sku_id", "brSkuId");
        mapping.put("author_id", "brAuthorId");
        ESItemAttrProcessor processor = newProcessor(mapping);
        processor.setDefaultValueConfig(defaultValues("brSkuId", "0", "brAuthorId", "delete"));
        installLocalCache(processor);
        invoke(processor, "cacheMissingFields", new Class[] { Collection.class }, Collections.singletonList("2"));

        BasicRecallItem item = new BasicRecallItem();
        item.recallItemId("2");
        Map<String, List<BasicRecallItem>> itemMap = singletonItemMap("2", item);
        Set<String> foundIds = new HashSet<>();
        Set<BasicRecallItem> deletedItems = new HashSet<>();

        List<String> idsToFetch = invoke(processor, "patchCachedIds",
                new Class[] { Map.class, List.class, Set.class, Set.class }, itemMap, Collections.singletonList("2"),
                foundIds, deletedItems);

        Assert.assertTrue(idsToFetch.isEmpty());
        Assert.assertTrue(foundIds.contains("2"));
        Assert.assertEquals("0", item.subItemId());
        Assert.assertTrue(deletedItems.contains(item));
    }

    @Test
    public void mgetPatchesExistingDocsAndLeavesMissingDocsForDefaults() throws Exception {
        ESItemAttrProcessor processor = newProcessor(defaultMapping());
        processor.setIdFieldName("_id");
        processor.setDefaultValueConfig(defaultValues("title", "default-title"));
        installLocalCache(processor);

        RestHighLevelClient client = Mockito.mock(RestHighLevelClient.class);
        Mockito.when(client.mget(any(MultiGetRequest.class), eq(RequestOptions.DEFAULT)))
            .thenReturn(new MultiGetResponse(new MultiGetItemResponse[] {
                    new MultiGetItemResponse(existingGetResponse("1", "{\"sku_id\":\"sku-1\",\"title\":\"hit\"}"),
                            null),
                    new MultiGetItemResponse(missingGetResponse("2"), null), new MultiGetItemResponse(null,
                            new MultiGetResponse.Failure("item-index", "_doc", "3", new RuntimeException("boom"))) }));

        BasicRecallItem item1 = recallItem("1");
        BasicRecallItem item2 = recallItem("2");
        BasicRecallItem item3 = recallItem("3");
        Map<String, List<BasicRecallItem>> itemMap = new LinkedHashMap<>();
        itemMap.put("1", Collections.singletonList(item1));
        itemMap.put("2", Collections.singletonList(item2));
        itemMap.put("3", Collections.singletonList(item3));
        Set<String> foundIds = new HashSet<>();
        Set<String> failedIds = new HashSet<>();
        Set<BasicRecallItem> deletedItems = new HashSet<>();

        invoke(processor, "mgetAndPatchOneBatch",
                new Class[] { RestHighLevelClient.class, Map.class, List.class, Set.class, Set.class, Set.class },
                client, itemMap, Arrays.asList("1", "2", "3"), foundIds, failedIds, deletedItems);
        invoke(processor, "applyMissingDocDefaults", new Class[] { Map.class, Set.class, Set.class, Set.class },
                itemMap, foundIds, failedIds, deletedItems);

        Assert.assertEquals("sku-1", item1.subItemId());
        Assert.assertEquals("hit", item1.extData().get("title"));
        Assert.assertEquals("default-title", item2.extData().get("title"));
        Assert.assertTrue(failedIds.contains("3"));
        Assert.assertNull(item3.extData().get("title"));
    }

    private ESItemAttrProcessor newProcessor(Map<String, String> mapping) {
        ESItemAttrProcessor processor = new ESItemAttrProcessor();
        processor.getRecallConfig().setIndexName("item-index");
        processor.getRecallConfig().setFieldMapping(mapping);
        processor.setIdFieldName("live_id");
        processor.setFieldCacheEnabled(true);
        return processor;
    }

    private Map<String, String> defaultMapping() {
        Map<String, String> mapping = new LinkedHashMap<>();
        mapping.put("sku_id", "brSkuId");
        mapping.put("title", "title");
        return mapping;
    }

    private Map<String, Object> defaultValues(Object... keyValues) {
        Map<String, Object> defaults = new HashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            defaults.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return defaults;
    }

    private BasicRecallItem recallItem(String id) {
        BasicRecallItem item = new BasicRecallItem();
        item.recallItemId(id);
        return item;
    }

    private Map<String, List<BasicRecallItem>> singletonItemMap(String id, BasicRecallItem item) {
        Map<String, List<BasicRecallItem>> itemMap = new LinkedHashMap<>();
        itemMap.put(id, Collections.singletonList(item));
        return itemMap;
    }

    private void installLocalCache(ESItemAttrProcessor processor) throws Exception {
        Field cacheField = ESItemAttrProcessor.class.getDeclaredField("fieldValueCache");
        cacheField.setAccessible(true);
        cacheField.set(processor, Caffeine.newBuilder().build());
    }

    private GetResponse existingGetResponse(String id, String jsonSource) {
        return new GetResponse(new GetResult("item-index", "_doc", id, 1L, 1L, 1L, true, new BytesArray(jsonSource),
                Collections.emptyMap(), Collections.emptyMap()));
    }

    private GetResponse missingGetResponse(String id) {
        return new GetResponse(new GetResult("item-index", "_doc", id, -1L, -1L, -1L, false, null,
                Collections.emptyMap(), Collections.emptyMap()));
    }

    @SuppressWarnings("unchecked")
    private <T> T invoke(ESItemAttrProcessor processor, String methodName, Class<?>[] parameterTypes, Object... args)
            throws Exception {
        Method method = ESItemAttrProcessor.class.getDeclaredMethod(methodName, parameterTypes);
        method.setAccessible(true);
        return (T) method.invoke(processor, args);
    }

}
