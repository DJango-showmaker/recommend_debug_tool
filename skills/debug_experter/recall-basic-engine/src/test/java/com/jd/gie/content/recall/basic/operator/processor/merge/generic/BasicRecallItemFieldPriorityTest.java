package com.jd.gie.content.recall.basic.operator.processor.merge.generic;

import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import org.junit.Assert;
import org.junit.Test;

/**
 * 测试字段值获取优先级
 */
public class BasicRecallItemFieldPriorityTest {

    @Test
    public void testFieldPriority_DirectFieldFirst() {
        BasicRecallItem item = new BasicRecallItem();

        // 设置直接成员变量
        item.recallItemKey("直接字段值");
        item.jimKey("直接jimKey");
        item.authorId("author123");

        // 同时在extData中设置同名字段
        item.extData().put("recallItemKey", "extData中的值");
        item.extData().put("jimKey", "extData中的jimKey");
        item.extData().put("authorId", "extDataAuthor");

        // 验证优先从直接字段获取
        Assert.assertEquals("直接字段值", item.getFieldValue("recallItemKey"));
        Assert.assertEquals("直接jimKey", item.getFieldValue("jimKey"));
        Assert.assertEquals("author123", item.getFieldValue("authorId"));
    }

    @Test
    public void testFieldPriority_ExtDataFallback() {
        BasicRecallItem item = new BasicRecallItem();

        // 只在extData中设置非直接字段
        item.extData().put("customField", "自定义值");
        item.extData().put("category", "电子产品");
        item.extData().put("brand", "Apple");

        // 验证从extData获取
        Assert.assertEquals("自定义值", item.getFieldValue("customField"));
        Assert.assertEquals("电子产品", item.getFieldValue("category"));
        Assert.assertEquals("Apple", item.getFieldValue("brand"));
    }

    @Test
    public void testFieldPriority_DirectFieldNull() {
        BasicRecallItem item = new BasicRecallItem();

        // 直接字段为null，extData有值
        item.recallItemKey(null);
        item.extData().put("recallItemKey", "extData中的值");

        // 直接字段优先，即使为null
        Assert.assertNull(item.getFieldValue("recallItemKey"));
    }

    @Test
    public void testFieldPriority_CompleteExample() {
        BasicRecallItem item = new BasicRecallItem();

        // 混合设置
        item.jimKey("jimKey123"); // 直接字段
        item.matchScore(95.5); // 直接字段
        item.extData().put("category", "电子"); // extData字段
        item.extData().put("brand", "Apple"); // extData字段
        item.extData().put("jimKey", "不应该获取这个"); // extData同名字段

        // 验证
        Assert.assertEquals("jimKey123", item.getFieldValue("jimKey")); // 直接字段优先
        Assert.assertEquals(95.5, item.getFieldValue("matchScore")); // 直接字段
        Assert.assertEquals("电子", item.getFieldValue("category")); // extData字段
        Assert.assertEquals("Apple", item.getFieldValue("brand")); // extData字段
    }

}
