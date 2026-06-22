package com.jd.gie.content.recall.basic.operator.processor.merge.generic;

import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.MergerStrategy;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.StrategyType;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl.CommonDeduplicationStrategy;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl.CommonFilterStrategy;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl.CommonQuotaStrategy;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl.CommonSortStrategy;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import org.apache.commons.collections4.CollectionUtils;
import org.junit.Assert;
import org.junit.Test;

import java.util.*;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;

public class GenericMergeProcessorTest {

    @Test
    public void testMergeBasic() {
        BasicRecallItem item1 = createItem("1", 10.0);
        BasicRecallItem item2 = createItem("2", 20.0);
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonDeduplicationStrategy(Collections.emptyMap()));
        addStrategy(strategies, new CommonSortStrategy(Collections.emptyMap()));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(2, result.getOutputCount());
        BasicRecallItem r1 = (BasicRecallItem) result.data().get(0).getFieldValue(brBasicRecallItem);
        BasicRecallItem r2 = (BasicRecallItem) result.data().get(1).getFieldValue(brBasicRecallItem);

        Assert.assertEquals("2", r1.recallItemKey()); // score 20.0
        Assert.assertEquals("1", r2.recallItemKey()); // score 10.0
    }

    @Test
    public void testDeduplication() {
        BasicRecallItem item1 = createItem("1", 10.0);
        BasicRecallItem item2 = createItem("1", 20.0);
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonDeduplicationStrategy(Collections.emptyMap()));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(1, result.getOutputCount());
        BasicRecallItem r1 = (BasicRecallItem) result.data().get(0).getFieldValue(brBasicRecallItem);
        Assert.assertEquals("1", r1.recallItemKey());
        Assert.assertEquals(20.0, r1.matchScore(), 0.001);
    }

    @Test
    public void testFilter() {
        BasicRecallItem item1 = createItem("1", 10.0);
        BasicRecallItem item2 = createItem("bad", 20.0);
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonFilterStrategy(Collections.emptyMap()));

        MaterialItems result = executeMerge(items, strategies, -1);
        Assert.assertEquals(2, result.getOutputCount());
    }

    @Test
    public void testFilterInSupportsStringValuesBlankAndNull() {
        Map<String, Object> condition = new HashMap<>();
        condition.put("field", "authorId");
        condition.put("op", "in");
        condition.put("value", Arrays.asList("1", "2", "3", "", null));
        Map<String, Object> config = new HashMap<>();
        config.put("filterConfig", Collections.singletonList(condition));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonFilterStrategy(config));

        BasicRecallItem item1 = createItem("1");
        item1.authorId("");
        BasicRecallItem item2 = createItem("2");
        item2.authorId("1");
        BasicRecallItem item3 = createItem("3");
        item3.authorId("2");
        BasicRecallItem item4 = createItem("4");
        item4.authorId(null);
        BasicRecallItem item5 = createItem("5");
        item5.authorId("9");
        BasicRecallItem item6 = createItem("6");
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2, item3, item4, item5));
        items.add(item6);

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(5, result.getOutputCount());
        Assert.assertEquals("1", getResultItem(result, 0).recallItemKey());
        Assert.assertEquals("2", getResultItem(result, 1).recallItemKey());
        Assert.assertEquals("3", getResultItem(result, 2).recallItemKey());
        Assert.assertEquals("4", getResultItem(result, 3).recallItemKey());
        Assert.assertEquals("6", getResultItem(result, 4).recallItemKey());
    }

    @Test
    public void testFilterInDistinguishesNullAndBlank() {
        Map<String, Object> condition = new HashMap<>();
        condition.put("field", "authorId");
        condition.put("op", "in");
        condition.put("value", Arrays.asList(null, ""));
        Map<String, Object> config = new HashMap<>();
        config.put("filterConfig", Collections.singletonList(condition));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonFilterStrategy(config));

        BasicRecallItem item1 = createItem("1");
        item1.authorId("");
        BasicRecallItem item2 = createItem("2");
        item2.authorId(null);
        BasicRecallItem item3 = createItem("3");
        BasicRecallItem item4 = createItem("4");
        item4.authorId("abc");
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2, item3, item4));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(3, result.getOutputCount());
        Assert.assertEquals("1", getResultItem(result, 0).recallItemKey());
        Assert.assertEquals("2", getResultItem(result, 1).recallItemKey());
        Assert.assertEquals("3", getResultItem(result, 2).recallItemKey());
    }

    @Test
    public void testFilterInSupportsNumericValuesAndNull() {
        Map<String, Object> condition = new HashMap<>();
        condition.put("field", "mixedField");
        condition.put("op", "in");
        condition.put("value", Arrays.asList(1, 2, 3, null));
        Map<String, Object> config = new HashMap<>();
        config.put("filterConfig", Collections.singletonList(condition));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonFilterStrategy(config));

        BasicRecallItem item1 = createItem("1");
        item1.setFieldValue("mixedField", 1);
        BasicRecallItem item2 = createItem("2");
        item2.setFieldValue("mixedField", 2);
        BasicRecallItem item3 = createItem("3");
        item3.setFieldValue("mixedField", null);
        BasicRecallItem item4 = createItem("4");
        BasicRecallItem item5 = createItem("5");
        item5.setFieldValue("mixedField", 5);
        BasicRecallItem item6 = createItem("6");
        item6.setFieldValue("mixedField", "1");
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2, item3, item4, item5, item6));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(4, result.getOutputCount());
        Assert.assertEquals("1", getResultItem(result, 0).recallItemKey());
        Assert.assertEquals("2", getResultItem(result, 1).recallItemKey());
        Assert.assertEquals("3", getResultItem(result, 2).recallItemKey());
        Assert.assertEquals("4", getResultItem(result, 3).recallItemKey());
    }

    @Test
    public void testQuota() {
        BasicRecallItem item1 = createItem("1", 10.0);
        item1.type(1);
        BasicRecallItem item2 = createItem("2", 20.0);
        item2.type(1);
        BasicRecallItem item3 = createItem("3", 30.0);
        item3.type(1);
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2, item3));

        List<Map<String, Object>> rules = new ArrayList<>();
        Map<String, Object> rule = new HashMap<>();
        rule.put("dim", "type");
        rule.put("limit", 2);
        rules.add(rule);
        Map<String, Object> config = new HashMap<>();
        config.put("quotaConfig", rules);

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonSortStrategy(Collections.emptyMap()));
        addStrategy(strategies, new CommonQuotaStrategy(config));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(2, result.getOutputCount());
        BasicRecallItem r1 = (BasicRecallItem) result.data().get(0).getFieldValue(brBasicRecallItem);
        BasicRecallItem r2 = (BasicRecallItem) result.data().get(1).getFieldValue(brBasicRecallItem);
        Assert.assertEquals("3", r1.recallItemKey());
        Assert.assertEquals("2", r2.recallItemKey());
    }

    @Test
    public void testMultiDimQuota() {
        Map<String, Object> rule = new HashMap<>();
        rule.put("dim", Arrays.asList("A", "B"));
        rule.put("limit", 1);
        Map<String, Object> config = new HashMap<>();
        config.put("quotaConfig", Collections.singletonList(rule));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonQuotaStrategy(config));

        BasicRecallItem item1 = createItem("1");
        item1.setFieldValue("A", "1");
        item1.setFieldValue("B", "1");
        BasicRecallItem item2 = createItem("2");
        item2.setFieldValue("A", "1");
        item2.setFieldValue("B", "1");
        BasicRecallItem item3 = createItem("3");
        item3.setFieldValue("A", "1");
        item3.setFieldValue("B", "2");
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2, item3));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(2, result.getOutputCount());
        BasicRecallItem r1 = (BasicRecallItem) result.data().get(0).getFieldValue(brBasicRecallItem);
        BasicRecallItem r2 = (BasicRecallItem) result.data().get(1).getFieldValue(brBasicRecallItem);
        Assert.assertEquals("1", r1.recallItemKey());
        Assert.assertEquals("3", r2.recallItemKey());
    }

    @Test
    public void testMultipleRules() {
        Map<String, Object> rule1 = new HashMap<>();
        rule1.put("dim", "A");
        rule1.put("limit", 2);
        Map<String, Object> rule2 = new HashMap<>();
        rule2.put("dim", Arrays.asList("A", "B"));
        rule2.put("limit", 1);
        Map<String, Object> config = new HashMap<>();
        config.put("quotaConfig", Arrays.asList(rule1, rule2));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonQuotaStrategy(config));

        BasicRecallItem item1 = createItem("1");
        item1.setFieldValue("A", "1");
        item1.setFieldValue("B", "1");
        BasicRecallItem item2 = createItem("2");
        item2.setFieldValue("A", "1");
        item2.setFieldValue("B", "1");
        BasicRecallItem item3 = createItem("3");
        item3.setFieldValue("A", "1");
        item3.setFieldValue("B", "2");
        BasicRecallItem item4 = createItem("4");
        item4.setFieldValue("A", "1");
        item4.setFieldValue("B", "3");
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2, item3, item4));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(2, result.getOutputCount());
        BasicRecallItem r1 = (BasicRecallItem) result.data().get(0).getFieldValue(brBasicRecallItem);
        BasicRecallItem r2 = (BasicRecallItem) result.data().get(1).getFieldValue(brBasicRecallItem);
        Assert.assertEquals("1", r1.recallItemKey());
        Assert.assertEquals("3", r2.recallItemKey());
    }

    @Test
    public void testQuotaSkipsItemWhenFieldMissing() {
        Map<String, Object> rule = new HashMap<>();
        rule.put("dim", "authorId");
        rule.put("limit", 1);
        Map<String, Object> config = new HashMap<>();
        config.put("quotaConfig", Collections.singletonList(rule));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonQuotaStrategy(config));

        BasicRecallItem item1 = createItem("1");
        item1.authorId("100");
        BasicRecallItem item2 = createItem("2");
        item2.authorId("100");
        BasicRecallItem item3 = createItem("3");
        BasicRecallItem item4 = createItem("4");
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2, item3, item4));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(3, result.getOutputCount());
        Assert.assertEquals("1", getResultItem(result, 0).recallItemKey());
        Assert.assertEquals("3", getResultItem(result, 1).recallItemKey());
        Assert.assertEquals("4", getResultItem(result, 2).recallItemKey());
    }

    @Test
    public void testQuotaSkipsItemWhenMultiDimFieldMissing() {
        Map<String, Object> rule = new HashMap<>();
        rule.put("dim", Arrays.asList("A", "B"));
        rule.put("limit", 1);
        Map<String, Object> config = new HashMap<>();
        config.put("quotaConfig", Collections.singletonList(rule));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonQuotaStrategy(config));

        BasicRecallItem item1 = createItem("1");
        item1.setFieldValue("A", "1");
        item1.setFieldValue("B", "1");
        BasicRecallItem item2 = createItem("2");
        item2.setFieldValue("A", "1");
        item2.setFieldValue("B", "1");
        BasicRecallItem item3 = createItem("3");
        item3.setFieldValue("A", "1");
        BasicRecallItem item4 = createItem("4");
        item4.setFieldValue("B", "1");
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2, item3, item4));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(3, result.getOutputCount());
        Assert.assertEquals("1", getResultItem(result, 0).recallItemKey());
        Assert.assertEquals("3", getResultItem(result, 1).recallItemKey());
        Assert.assertEquals("4", getResultItem(result, 2).recallItemKey());
    }

    public void testDedupDefaultSortByScore() {
        Map<String, Object> config = new HashMap<>();
        config.put("dedupKeys", Collections.singletonList("recallItemKey"));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonDeduplicationStrategy(config));

        BasicRecallItem item1 = createItem("1");
        item1.matchScore(10.0);
        item1.matchPriority(10);
        BasicRecallItem item2 = createItem("1");
        item2.matchScore(20.0);
        item2.matchPriority(20);
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(1, result.getOutputCount());
        BasicRecallItem r1 = (BasicRecallItem) result.data().get(0).getFieldValue(brBasicRecallItem);
        Assert.assertEquals(20.0, r1.matchScore(), 0.001);
        Assert.assertEquals(20, r1.matchPriority().intValue());
    }

    @Test
    public void testDedupWithMultiFieldSortConfig() {
        Map<String, Object> config = new HashMap<>();
        config.put("dedupKeys", Collections.singletonList("recallItemKey"));

        Map<String, Object> sortConfig = new HashMap<>();
        List<Map<String, Object>> sortFields = Arrays.asList(createSortField("matchPriority", "desc"),
                createSortField("matchScore", "desc"));
        sortConfig.put("sortFields", sortFields);
        config.put("sortConfig", sortConfig);

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonDeduplicationStrategy(config));

        BasicRecallItem item1 = createItem("1", 99.0);
        item1.matchPriority(10);
        BasicRecallItem item2 = createItem("1", 88.0);
        item2.matchPriority(20);
        BasicRecallItem item3 = createItem("2", 66.0);
        item3.matchPriority(5);
        BasicRecallItem item4 = createItem("2", 77.0);
        item4.matchPriority(5);
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2, item3, item4));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(2, result.getOutputCount());
        BasicRecallItem r1 = (BasicRecallItem) result.data().get(0).getFieldValue(brBasicRecallItem);
        BasicRecallItem r2 = (BasicRecallItem) result.data().get(1).getFieldValue(brBasicRecallItem);
        Assert.assertEquals("1", r1.recallItemKey());
        Assert.assertEquals(20, r1.matchPriority().intValue());
        Assert.assertEquals(88.0, r1.matchScore(), 0.001);
        Assert.assertEquals("2", r2.recallItemKey());
        Assert.assertEquals(77.0, r2.matchScore(), 0.001);
    }

    @Test
    public void testDedupSortConfigOverridesDefaultScoreSort() {
        Map<String, Object> config = new HashMap<>();
        config.put("dedupKeys", Collections.singletonList("recallItemKey"));

        Map<String, Object> sortConfig = new HashMap<>();
        sortConfig.put("sortFields", Collections.singletonList(createSortField("matchPriority", "desc")));
        config.put("sortConfig", sortConfig);

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonDeduplicationStrategy(config));

        BasicRecallItem item1 = createItem("1", 90.0);
        item1.matchPriority(10);
        BasicRecallItem item2 = createItem("1", 80.0);
        item2.matchPriority(20);
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(1, result.getOutputCount());
        BasicRecallItem r1 = (BasicRecallItem) result.data().get(0).getFieldValue(brBasicRecallItem);
        Assert.assertEquals(20, r1.matchPriority().intValue());
        Assert.assertEquals(80.0, r1.matchScore(), 0.001);
    }

    @Test
    public void testDedupWithSortValueMappingSortConfig() {
        Map<String, Object> config = new HashMap<>();
        config.put("dedupKeys", Collections.singletonList("recallItemKey"));

        Map<String, Object> sortConfig = new HashMap<>();
        Map<String, Object> sortField = createSortField("anchorLevel", "asc");
        Map<String, Integer> sortValueMapping = new LinkedHashMap<>();
        sortValueMapping.put("s", 1);
        sortValueMapping.put("a", 2);
        sortValueMapping.put("b", 3);
        sortValueMapping.put("c", 4);
        sortField.put("sortValueMapping", sortValueMapping);
        sortConfig.put("sortFields", Collections.singletonList(sortField));
        config.put("sortConfig", sortConfig);

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonDeduplicationStrategy(config));

        BasicRecallItem item1 = createItem("1", 90.0);
        item1.setFieldValue("anchorLevel", "b");
        BasicRecallItem item2 = createItem("1", 80.0);
        item2.setFieldValue("anchorLevel", "s");
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(1, result.getOutputCount());
        BasicRecallItem r1 = (BasicRecallItem) result.data().get(0).getFieldValue(brBasicRecallItem);
        Assert.assertEquals("s", r1.getFieldValue("anchorLevel"));
        Assert.assertEquals(80.0, r1.matchScore(), 0.001);
    }

    @Test
    public void testDedupSkipsItemWhenFieldMissing() {
        Map<String, Object> config = new HashMap<>();
        config.put("dedupKeys", Collections.singletonList("authorId"));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonDeduplicationStrategy(config));

        BasicRecallItem item1 = createItem("1", 90.0);
        item1.authorId("100");
        BasicRecallItem item2 = createItem("2", 80.0);
        item2.authorId("100");
        BasicRecallItem item3 = createItem("3", 70.0);
        BasicRecallItem item4 = createItem("4", 60.0);
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2, item3, item4));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(3, result.getOutputCount());
        Assert.assertEquals("1", getResultItem(result, 0).recallItemKey());
        Assert.assertEquals("3", getResultItem(result, 1).recallItemKey());
        Assert.assertEquals("4", getResultItem(result, 2).recallItemKey());
    }

    @Test
    public void testDedupSkipsItemWhenMultiDimFieldMissing() {
        Map<String, Object> config = new HashMap<>();
        config.put("dedupKeys", Arrays.asList("A", "B"));

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        addStrategy(strategies, new CommonDeduplicationStrategy(config));

        BasicRecallItem item1 = createItem("1", 90.0);
        item1.setFieldValue("A", "1");
        item1.setFieldValue("B", "1");
        BasicRecallItem item2 = createItem("2", 80.0);
        item2.setFieldValue("A", "1");
        item2.setFieldValue("B", "1");
        BasicRecallItem item3 = createItem("3", 70.0);
        item3.setFieldValue("A", "1");
        BasicRecallItem item4 = createItem("4", 60.0);
        item4.setFieldValue("B", "1");
        List<BasicRecallItem> items = new ArrayList<>(Arrays.asList(item1, item2, item3, item4));

        MaterialItems result = executeMerge(items, strategies, -1);

        Assert.assertEquals(3, result.getOutputCount());
        Assert.assertEquals("1", getResultItem(result, 0).recallItemKey());
        Assert.assertEquals("3", getResultItem(result, 1).recallItemKey());
        Assert.assertEquals("4", getResultItem(result, 2).recallItemKey());
    }

    @Test
    public void testMergeTopNConfig() {
        List<BasicRecallItem> items = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            items.add(createItem(String.valueOf(i)));
        }

        Map<StrategyType, List<MergerStrategy>> strategies = new HashMap<>();
        // No strategies, just test Limit
        MaterialItems result = executeMerge(items, strategies, 10);
        Assert.assertEquals(10, result.getOutputCount());
    }

    // --- Helpers ---

    private void addStrategy(Map<StrategyType, List<MergerStrategy>> strategies, MergerStrategy strategy) {
        strategies.computeIfAbsent(strategy.getType(), k -> new ArrayList<>()).add(strategy);
    }

    private BasicRecallItem createItem(String key, double score) {
        BasicRecallItem item = new BasicRecallItem();
        item.recallItemKey(key);
        item.matchScore(score);
        return item;
    }

    private BasicRecallItem createItem(String key) {
        BasicRecallItem item = new BasicRecallItem();
        item.recallItemKey(key);
        return item;
    }

    private Map<String, Object> createSortField(String field, String order) {
        Map<String, Object> sortField = new HashMap<>();
        sortField.put("field", field);
        sortField.put("order", order);
        return sortField;
    }

    private BasicRecallItem getResultItem(MaterialItems result, int index) {
        return (BasicRecallItem) result.data().get(index).getFieldValue(brBasicRecallItem);
    }

    private MaterialItems executeMerge(List<BasicRecallItem> allItems,
            Map<StrategyType, List<MergerStrategy>> strategies, int mergeTopN) {
        if (allItems == null || allItems.isEmpty()) {
            return new MaterialItems(Collections.emptyList());
        }

        List<BasicRecallItem> result = allItems;

        // Order: DEDUPLICATION -> FILTER -> SORT -> QUOTA
        StrategyType[] order = { StrategyType.DEDUPLICATION, StrategyType.FILTER, StrategyType.SORT,
                StrategyType.QUOTA };

        for (StrategyType type : order) {
            List<MergerStrategy> typeStrategies = strategies.get(type);
            if (CollectionUtils.isEmpty(typeStrategies)) {
                continue;
            }

            for (MergerStrategy strategy : typeStrategies) {
                // Pass null context as we verified it's unused in these strategies
                result = strategy.execute(result, null);
                if (CollectionUtils.isEmpty(result)) {
                    break;
                }
            }

            if (CollectionUtils.isEmpty(result)) {
                break;
            }
        }

        if (mergeTopN > 0 && result.size() > mergeTopN) {
            result = result.subList(0, mergeTopN);
        }

        // Convert to MaterialItems
        List<SimpleDoc> dataList = new ArrayList<>();
        if (result != null) {
            for (BasicRecallItem item : result) {
                SimpleDoc simpleDoc = new SimpleDoc();
                simpleDoc.setFieldValue(brBasicRecallItem, item);
                dataList.add(simpleDoc);
            }
        }
        return new MaterialItems(dataList);
    }

}
