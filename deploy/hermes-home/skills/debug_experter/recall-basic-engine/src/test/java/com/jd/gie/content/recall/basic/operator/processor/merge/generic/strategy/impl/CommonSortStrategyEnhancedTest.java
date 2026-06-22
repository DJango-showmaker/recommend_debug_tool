package com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl;

import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.framework.common.config.context.ContextHolder;
import com.jd.gie.framework.common.config.context.ProcessContext;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;

import java.util.*;

import static org.mockito.Mockito.when;

/**
 * CommonSortStrategy 增强功能测试
 */
public class CommonSortStrategyEnhancedTest {

    private CommonSortStrategy strategy;

    private ProcessContext mockContext;

    private Map<String, ContextHolder<Object>> contextDataMap;

    @Before
    public void setUp() {
        mockContext = Mockito.mock(ProcessContext.class);
        contextDataMap = new HashMap<>();
        when(mockContext.getContextData()).thenReturn((Map) contextDataMap);
    }

    // ========== 多字段排序测试 ==========

    @Test
    public void testMultiFieldSort() {
        // 创建测试数据：先按valueScore排序，valueScore相同时按matchScore降序
        BasicRecallItem item1 = createItemWithTwoScores("item1", 80.0, 100.0);
        BasicRecallItem item2 = createItemWithTwoScores("item2", 90.0, 100.0);
        BasicRecallItem item3 = createItemWithTwoScores("item3", 85.0, 200.0);
        BasicRecallItem item4 = createItemWithTwoScores("item4", 95.0, 200.0);

        Map<String, Object> sortConfig = new HashMap<>();
        List<Map<String, Object>> sortFields = Arrays.asList(createFieldConfig("valueScore", "asc"),
                createFieldConfig("matchScore", "desc"));
        sortConfig.put("sortFields", sortFields);

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("sortConfig", sortConfig);
        strategy = new CommonSortStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3, item4), mockContext);

        // 期望顺序：valueScore=100(matchScore:90,80), valueScore=200(matchScore:95,85)
        Assert.assertEquals("item2", result.get(0).recallItemKey()); // 100, 90
        Assert.assertEquals("item1", result.get(1).recallItemKey()); // 100, 80
        Assert.assertEquals("item4", result.get(2).recallItemKey()); // 200, 95
        Assert.assertEquals("item3", result.get(3).recallItemKey()); // 200, 85
    }

    @Test
    public void testSortValueMappingSort() {
        BasicRecallItem item1 = createItem("item1", 80.0, null);
        item1.setFieldValue("anchorLevel", "b");
        BasicRecallItem item2 = createItem("item2", 90.0, null);
        item2.setFieldValue("anchorLevel", "s");
        BasicRecallItem item3 = createItem("item3", 85.0, null);
        item3.setFieldValue("anchorLevel", "a");
        BasicRecallItem item4 = createItem("item4", 95.0, null);
        item4.setFieldValue("anchorLevel", "c");

        Map<String, Object> sortConfig = new HashMap<>();
        Map<String, Integer> sortValueMapping = new LinkedHashMap<>();
        sortValueMapping.put("s", 1);
        sortValueMapping.put("a", 2);
        sortValueMapping.put("b", 3);
        sortValueMapping.put("c", 4);
        List<Map<String, Object>> sortFields = Collections
            .singletonList(createFieldConfig("anchorLevel", "asc", sortValueMapping));
        sortConfig.put("sortFields", sortFields);

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("sortConfig", sortConfig);
        strategy = new CommonSortStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3, item4), mockContext);

        Assert.assertEquals("item2", result.get(0).recallItemKey());
        Assert.assertEquals("item3", result.get(1).recallItemKey());
        Assert.assertEquals("item1", result.get(2).recallItemKey());
        Assert.assertEquals("item4", result.get(3).recallItemKey());
    }

    // ========== 分支优先级排序测试 ==========

    @Test
    public void testBranchSort_WithPriority() {
        // 创建测试数据：3个分支，每个分支2个item
        BasicRecallItem item1 = createItemWithBranch("item1", 80.0, "算法A");
        BasicRecallItem item2 = createItemWithBranch("item2", 90.0, "算法A");
        BasicRecallItem item3 = createItemWithBranch("item3", 85.0, "算法B");
        BasicRecallItem item4 = createItemWithBranch("item4", 95.0, "算法B");
        BasicRecallItem item5 = createItemWithBranch("item5", 88.0, "算法C");
        BasicRecallItem item6 = createItemWithBranch("item6", 92.0, "算法C");

        // 配置分支优先级：算法B(1) > 算法C(2) > 算法A(3)
        Map<String, Object> sortConfig = new HashMap<>();
        sortConfig.put("branchField", "matchName");

        Map<String, Object> branchPriority = new HashMap<>();
        branchPriority.put("算法B", 1);
        branchPriority.put("算法C", 2);
        branchPriority.put("算法A", 3);
        sortConfig.put("branchPriority", branchPriority);

        // 组内按matchScore降序
        List<Map<String, Object>> sortFields = Arrays.asList(createFieldConfig("matchScore", "desc"));
        sortConfig.put("sortFields", sortFields);

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("sortConfig", sortConfig);
        strategy = new CommonSortStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3, item4, item5, item6),
                mockContext);

        // 期望顺序：算法B(95,85), 算法C(92,88), 算法A(90,80)
        Assert.assertEquals("item4", result.get(0).recallItemKey()); // 算法B, 95
        Assert.assertEquals("item3", result.get(1).recallItemKey()); // 算法B, 85
        Assert.assertEquals("item6", result.get(2).recallItemKey()); // 算法C, 92
        Assert.assertEquals("item5", result.get(3).recallItemKey()); // 算法C, 88
        Assert.assertEquals("item2", result.get(4).recallItemKey()); // 算法A, 90
        Assert.assertEquals("item1", result.get(5).recallItemKey()); // 算法A, 80
    }

    @Test
    public void testBranchSort_WithPriorityAndSortValueMapping() {
        BasicRecallItem item1 = createItem("item1", 80.0, null);
        item1.setFieldValue("source", "Hot");
        item1.setFieldValue("anchorLevel", "b");

        BasicRecallItem item2 = createItem("item2", 70.0, null);
        item2.setFieldValue("source", "Hot");
        item2.setFieldValue("anchorLevel", "s");

        BasicRecallItem item3 = createItem("item3", 95.0, null);
        item3.setFieldValue("source", "CF");
        item3.setFieldValue("anchorLevel", "a");

        BasicRecallItem item4 = createItem("item4", 60.0, null);
        item4.setFieldValue("source", "CF");
        item4.setFieldValue("anchorLevel", "s");

        Map<String, Object> sortConfig = new HashMap<>();
        sortConfig.put("branchField", "source");

        Map<String, Object> branchPriority = new HashMap<>();
        branchPriority.put("Hot", 1);
        branchPriority.put("CF", 2);
        sortConfig.put("branchPriority", branchPriority);

        Map<String, Integer> sortValueMapping = new LinkedHashMap<>();
        sortValueMapping.put("s", 1);
        sortValueMapping.put("a", 2);
        sortValueMapping.put("b", 3);
        sortValueMapping.put("c", 4);
        List<Map<String, Object>> sortFields = Arrays.asList(createFieldConfig("anchorLevel", "asc", sortValueMapping),
                createFieldConfig("matchScore", "desc"));
        sortConfig.put("sortFields", sortFields);

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("sortConfig", sortConfig);
        strategy = new CommonSortStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3, item4), mockContext);

        Assert.assertEquals("item2", result.get(0).recallItemKey()); // Hot, s
        Assert.assertEquals("item1", result.get(1).recallItemKey()); // Hot, b
        Assert.assertEquals("item4", result.get(2).recallItemKey()); // CF, s
        Assert.assertEquals("item3", result.get(3).recallItemKey()); // CF, a
    }

    @Test
    public void testBranchSort_WithoutPriority() {
        // 创建测试数据：有分支字段但无优先级配置
        BasicRecallItem item1 = createItemWithBranch("item1", 80.0, "算法A");
        BasicRecallItem item2 = createItemWithBranch("item2", 90.0, "算法B");
        BasicRecallItem item3 = createItemWithBranch("item3", 85.0, "算法A");

        Map<String, Object> sortConfig = new HashMap<>();
        sortConfig.put("branchField", "matchName");

        // 组内按matchScore降序
        List<Map<String, Object>> sortFields = Arrays.asList(createFieldConfig("matchScore", "desc"));
        sortConfig.put("sortFields", sortFields);

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("sortConfig", sortConfig);
        strategy = new CommonSortStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3), mockContext);

        // 期望：按原顺序分组，组内按matchScore降序
        Assert.assertEquals(3, result.size());
        // 算法A组：item3(85), item1(80)
        // 算法B组：item2(90)
    }

    // ========== 向后兼容测试 ==========

    @Test
    public void testBackwardCompatibility_SimpleConfig() {
        BasicRecallItem item1 = createItem("item1", 80.0, null);
        BasicRecallItem item2 = createItem("item2", 90.0, null);
        BasicRecallItem item3 = createItem("item3", 70.0, null);

        Map<String, Object> sortConfig = new HashMap<>();
        sortConfig.put("field", "matchScore");
        sortConfig.put("order", "desc");

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("sortConfig", sortConfig);
        strategy = new CommonSortStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3), mockContext);

        // 期望降序
        Assert.assertEquals("item2", result.get(0).recallItemKey()); // 90
        Assert.assertEquals("item1", result.get(1).recallItemKey()); // 80
        Assert.assertEquals("item3", result.get(2).recallItemKey()); // 70
    }

    @Test
    public void testDefaultSort() {
        BasicRecallItem item1 = createItem("item1", 80.0, null);
        BasicRecallItem item2 = createItem("item2", 90.0, null);
        BasicRecallItem item3 = createItem("item3", 70.0, null);

        // 无配置，使用默认matchScore降序
        strategy = new CommonSortStrategy(Collections.emptyMap());
        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3), mockContext);

        Assert.assertEquals("item2", result.get(0).recallItemKey()); // 90
        Assert.assertEquals("item1", result.get(1).recallItemKey()); // 80
        Assert.assertEquals("item3", result.get(2).recallItemKey()); // 70
    }

    // ========== 辅助方法 ==========

    private BasicRecallItem createItem(String key, Double score, String category) {
        BasicRecallItem item = new BasicRecallItem();
        item.recallItemKey(key);
        item.matchScore(score);
        if (category != null) {
            item.extData().put("category", category);
        }
        return item;
    }

    private BasicRecallItem createItemWithBranch(String key, Double score, String matchName) {
        BasicRecallItem item = new BasicRecallItem();
        item.recallItemKey(key);
        item.matchScore(score);
        item.matchName(matchName);
        return item;
    }

    private BasicRecallItem createItemWithTwoScores(String key, Double matchScore, Double valueScore) {
        BasicRecallItem item = new BasicRecallItem();
        item.recallItemKey(key);
        item.matchScore(matchScore);
        item.valueScore(valueScore);
        return item;
    }

    private Map<String, Object> createFieldConfig(String field, String order) {
        Map<String, Object> config = new HashMap<>();
        config.put("field", field);
        config.put("order", order);
        return config;
    }

    private Map<String, Object> createFieldConfig(String field, String order, Map<String, Integer> sortValueMapping) {
        Map<String, Object> config = createFieldConfig(field, order);
        config.put("sortValueMapping", sortValueMapping);
        return config;
    }

}
