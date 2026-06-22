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
 * CommonFilterStrategy 增强功能测试
 */
public class CommonFilterStrategyEnhancedTest {

    private CommonFilterStrategy strategy;

    private ProcessContext mockContext;

    private Map<String, ContextHolder<Object>> contextDataMap;

    @Before
    public void setUp() {
        mockContext = Mockito.mock(ProcessContext.class);
        contextDataMap = new HashMap<>();
        when(mockContext.getContextData()).thenReturn((Map) contextDataMap);
    }

    // ========== EQ/NEQ 测试 ==========

    @Test
    public void testFilterOp_EQ() {
        BasicRecallItem item1 = createItem("item1", 80.0, "电子");
        BasicRecallItem item2 = createItem("item2", 90.0, "图书");

        List<Map<String, Object>> config = Arrays.asList(createConditionMap("category", "eq", "电子"));

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("filterConfig", config);
        strategy = new CommonFilterStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2), mockContext);

        Assert.assertEquals(1, result.size());
        Assert.assertEquals("item1", result.get(0).recallItemKey());
    }

    @Test
    public void testFilterOp_NEQ() {
        BasicRecallItem item1 = createItem("item1", 80.0, "电子");
        BasicRecallItem item2 = createItem("item2", 90.0, "图书");

        List<Map<String, Object>> config = Arrays.asList(createConditionMap("category", "neq", "电子"));

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("filterConfig", config);
        strategy = new CommonFilterStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2), mockContext);

        Assert.assertEquals(1, result.size());
        Assert.assertEquals("item2", result.get(0).recallItemKey());
    }

    // ========== GT/GTE/LT/LTE 测试 ==========

    @Test
    public void testFilterOp_GT() {
        BasicRecallItem item1 = createItem("item1", 80.0, null);
        BasicRecallItem item2 = createItem("item2", 90.0, null);
        BasicRecallItem item3 = createItem("item3", 70.0, null);

        List<Map<String, Object>> config = Arrays.asList(createConditionMap("matchScore", "gt", 80.0));

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("filterConfig", config);
        strategy = new CommonFilterStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3), mockContext);

        Assert.assertEquals(1, result.size());
        Assert.assertEquals("item2", result.get(0).recallItemKey());
    }

    @Test
    public void testFilterOp_GTE() {
        BasicRecallItem item1 = createItem("item1", 80.0, null);
        BasicRecallItem item2 = createItem("item2", 90.0, null);
        BasicRecallItem item3 = createItem("item3", 70.0, null);

        List<Map<String, Object>> config = Arrays.asList(createConditionMap("matchScore", "gte", 80.0));

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("filterConfig", config);
        strategy = new CommonFilterStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3), mockContext);

        Assert.assertEquals(2, result.size());
    }

    // ========== IN/NOT_IN 测试 ==========

    @Test
    public void testFilterOp_IN() {
        BasicRecallItem item1 = createItem("item1", 80.0, "电子");
        BasicRecallItem item2 = createItem("item2", 90.0, "图书");
        BasicRecallItem item3 = createItem("item3", 70.0, "家居");

        List<Map<String, Object>> config = Arrays
            .asList(createConditionMap("category", "in", Arrays.asList("电子", "图书")));

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("filterConfig", config);
        strategy = new CommonFilterStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3), mockContext);

        Assert.assertEquals(2, result.size());
    }

    @Test
    public void testFilterOp_NOT_IN() {
        BasicRecallItem item1 = createItem("item1", 80.0, "电子");
        BasicRecallItem item2 = createItem("item2", 90.0, "图书");
        BasicRecallItem item3 = createItem("item3", 70.0, "家居");

        List<Map<String, Object>> config = Arrays
            .asList(createConditionMap("category", "not_in", Arrays.asList("电子", "图书")));

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("filterConfig", config);
        strategy = new CommonFilterStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3), mockContext);

        Assert.assertEquals(1, result.size());
        Assert.assertEquals("item3", result.get(0).recallItemKey());
    }

    // ========== IS_NULL/NOT_NULL 测试 ==========

    @Test
    public void testFilterOp_NOT_NULL() {
        BasicRecallItem item1 = createItem("item1", 80.0, null);
        BasicRecallItem item2 = createItem("item2", 90.0, "电子");

        List<Map<String, Object>> config = Arrays.asList(createConditionMap("category", "not_null", null));

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("filterConfig", config);
        strategy = new CommonFilterStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2), mockContext);

        Assert.assertEquals(1, result.size());
        Assert.assertEquals("item2", result.get(0).recallItemKey());
    }

    // ========== BETWEEN 测试 ==========

    @Test
    public void testFilterOp_BETWEEN() {
        BasicRecallItem item1 = createItem("item1", 80.0, null);
        BasicRecallItem item2 = createItem("item2", 90.0, null);
        BasicRecallItem item3 = createItem("item3", 70.0, null);
        BasicRecallItem item4 = createItem("item4", 95.0, null);

        List<Map<String, Object>> config = Arrays
            .asList(createConditionMap("matchScore", "between", Arrays.asList(75.0, 92.0)));

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("filterConfig", config);
        strategy = new CommonFilterStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3, item4), mockContext);

        Assert.assertEquals(2, result.size()); // item1(80), item2(90)
    }

    // ========== 多条件AND测试 ==========

    @Test
    public void testFilterConfig_MultipleConditions_AND() {
        BasicRecallItem item1 = createItem("item1", 80.0, "电子");
        BasicRecallItem item2 = createItem("item2", 90.0, "电子");
        BasicRecallItem item3 = createItem("item3", 70.0, "图书");

        List<Map<String, Object>> config = Arrays.asList(createConditionMap("category", "eq", "电子"),
                createConditionMap("matchScore", "gte", 85.0));

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("filterConfig", config);
        strategy = new CommonFilterStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2, item3), mockContext);

        // 只有item2同时满足：category='电子' AND matchScore>=85
        Assert.assertEquals(1, result.size());
        Assert.assertEquals("item2", result.get(0).recallItemKey());
    }

    // ========== 向后兼容测试 ==========

    @Test
    public void testBackwardCompatibility_FilterMap() {
        BasicRecallItem item1 = createItem("item1", 80.0, "电子");
        BasicRecallItem item2 = createItem("item2", 90.0, "图书");

        Map<String, Object> filterMap = new HashMap<>();
        filterMap.put("category", "电子");

        Map<String, Object> strategyConfig = new HashMap<>();
        strategyConfig.put("filterMap", filterMap);
        strategy = new CommonFilterStrategy(strategyConfig);

        List<BasicRecallItem> result = strategy.execute(Arrays.asList(item1, item2), mockContext);

        Assert.assertEquals(1, result.size());
        Assert.assertEquals("item1", result.get(0).recallItemKey());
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

    private Map<String, Object> createConditionMap(String field, String op, Object value) {
        Map<String, Object> map = new HashMap<>();
        map.put("field", field);
        map.put("op", op);
        map.put("value", value);
        return map;
    }

}
