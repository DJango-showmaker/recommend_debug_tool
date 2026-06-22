package com.jd.gie.content.recall.basic.model;

import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class CompareOperationEnumTest {

    @Test
    public void testInUsesSetContainsForStringSet() {
        Set<String> candidates = new HashSet<>(Arrays.asList("100", "200"));

        Assert.assertTrue(CompareOperationEnum.IN.eval("100", candidates));
        Assert.assertFalse(CompareOperationEnum.IN.eval("300", candidates));
    }

    @Test
    public void testNotInUsesSetContainsForStringSet() {
        Set<String> candidates = new HashSet<>(Arrays.asList("100", "200"));

        Assert.assertFalse(CompareOperationEnum.NOT_IN.eval("100", candidates));
        Assert.assertTrue(CompareOperationEnum.NOT_IN.eval("300", candidates));
    }

    @Test
    public void testSetContainsSupportsNumberToStringConversion() {
        Set<String> candidates = new HashSet<>(Arrays.asList("100", "200"));

        Assert.assertTrue(CompareOperationEnum.IN.eval(100L, candidates));
        Assert.assertFalse(CompareOperationEnum.NOT_IN.eval(100L, candidates));
    }

}
