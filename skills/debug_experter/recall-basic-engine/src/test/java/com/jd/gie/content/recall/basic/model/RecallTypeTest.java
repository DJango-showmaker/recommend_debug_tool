package com.jd.gie.content.recall.basic.model;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * RecallType枚举测试类
 */
public class RecallTypeTest {

    @Test
    public void testGetByCode() {
        // 测试通过编码获取枚举值
        assertEquals(RecallType.KV, RecallType.fromCode("100"));
        assertEquals(RecallType.KKV, RecallType.fromCode("200"));
        assertEquals(RecallType.INDEX, RecallType.fromCode("300"));
        assertEquals(RecallType.EMB, RecallType.fromCode("400"));
    }

    @Test
    public void testGetByType() {
        // 测试通过类型名称获取枚举值
        assertEquals(RecallType.KV, RecallType.fromType("kv"));
        assertEquals(RecallType.KKV, RecallType.fromType("kkv"));
        assertEquals(RecallType.INDEX, RecallType.fromType("index"));
        assertEquals(RecallType.EMB, RecallType.fromType("emb"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testInvalidCode() {
        // 测试无效编码抛出异常
        RecallType.fromCode("999");
    }

    @Test
    public void testSafeMethods() {
        // 测试安全方法不会抛出异常
        assertNull(RecallType.safeFromCode("999"));
        assertNull(RecallType.safeFromType("invalid"));

        assertNotNull(RecallType.safeFromCode("100"));
        assertNotNull(RecallType.safeFromType("kv"));
    }

    @Test
    public void testValidation() {
        // 测试验证方法
        assertTrue(RecallType.isValidCode("100"));
        assertTrue(RecallType.isValidCode("200"));
        assertTrue(RecallType.isValidCode("300"));
        assertTrue(RecallType.isValidCode("400"));
        assertFalse(RecallType.isValidCode("999"));

        assertTrue(RecallType.isValidType("kv"));
        assertTrue(RecallType.isValidType("kkv"));
        assertTrue(RecallType.isValidType("index"));
        assertTrue(RecallType.isValidType("emb"));
        assertFalse(RecallType.isValidType("invalid"));
    }

    @Test
    public void testGetAllValues() {
        // 测试获取所有值
        String[] codes = RecallType.getAllCodes();
        String[] types = RecallType.getAllTypes();

        assertEquals(4, codes.length);
        assertEquals(4, types.length);

        // 验证包含所有预期值
        assertArrayContains(codes, "100");
        assertArrayContains(codes, "200");
        assertArrayContains(codes, "300");
        assertArrayContains(codes, "400");

        assertArrayContains(types, "kv");
        assertArrayContains(types, "kkv");
        assertArrayContains(types, "index");
        assertArrayContains(types, "emb");
    }

    @Test
    public void testGetInstanceProperties() {
        // 测试实例属性
        RecallType kv = RecallType.KV;
        assertEquals("kv", kv.getType());
        assertEquals("100", kv.getCode());
        assertEquals("KV召回", kv.getDescription());
        assertEquals("KV", kv.toString());
    }

    private void assertArrayContains(String[] array, String expected) {
        boolean found = false;
        for (String item : array) {
            if (item.equals(expected)) {
                found = true;
                break;
            }
        }
        assertTrue("数组应包含元素: " + expected, found);
    }

}