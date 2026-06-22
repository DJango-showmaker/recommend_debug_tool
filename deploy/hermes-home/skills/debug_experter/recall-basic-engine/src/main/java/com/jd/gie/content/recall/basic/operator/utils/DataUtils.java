package com.jd.gie.content.recall.basic.operator.utils;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.jd.gie.core.model.base.AllFieldName;
import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import org.springframework.util.CollectionUtils;

import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

public class DataUtils {

    public static void fillCoverSkuInfo(Row item) {
        DataSet<Row> skuBOList = item.getFieldValue(AllFieldName.skuDataSet);
        if (Objects.isNull(skuBOList) || CollectionUtils.isEmpty(skuBOList.getData())) {
            return;
        }
        // 找到打分最大的SKU，如果打分阶段失败，获取的分数为null，使用第0个SKU做为打分最大SKU
        Row skuBO = Collections.max(skuBOList.getData(),
                Comparator.comparing(skuItem -> (Double) skuItem.getFieldValue(AllFieldName.score),
                        Comparator.nullsFirst(Comparator.naturalOrder())));
        item.setFieldValue("cover_sku", skuBO);
        List<Double> weights = skuBOList.getData()
            .stream()
            .map(skuItem -> (Double) skuItem.getFieldValue("cl_sku_weight"))
            .collect(Collectors.toList());
        item.setFieldValue("sku_weight_light", weights);
    }

    /**
     * 根据路径获取对象的指定属性值（不带缓存）。
     * @param root 起始对象。
     * @param path 属性路径，使用点号分隔。
     * @return 对应属性的值，若路径无效或属性不存在则返回 null。
     */
    public static Object getValueByPath(Object root, String path) {
        return getValueByPath(root, path, null);
    }

    /**
     * 根据路径获取对象的指定属性值（带缓存）。
     * @param root 起始对象。
     * @param path 属性路径，使用点号分隔。
     * @param cache 缓存，用于存储中间结果，传入null则不使用缓存。
     * @return 对应属性的值，若路径无效或属性不存在则返回 null。
     */
    public static Object getValueByPath(Object root, String path, Map<String, Object> cache) {
        if (root == null || path == null || path.isEmpty()) {
            return null;
        }
        String[] parts = path.split("\\.");
        Object current = root;
        StringBuilder prefix = new StringBuilder();
        for (String part : parts) {
            if (prefix.length() > 0) {
                prefix.append(".");
            }
            prefix.append(part);
            String prefixStr = prefix.toString();
            if (cache != null && cache.containsKey(prefixStr)) {
                current = cache.get(prefixStr);
            }
            else {
                if (current == null) {
                    if (cache != null) {
                        cache.put(prefixStr, null);
                    }
                    return null;
                }
                if (current instanceof Map) {
                    current = ((Map<?, ?>) current).get(part);
                }
                else {
                    try {
                        Field field = getField(current.getClass(), part);
                        if (field != null) {
                            field.setAccessible(true);
                            current = field.get(current);
                        }
                        else if (current instanceof String) {
                            try {
                                JSONObject obj = JSON.parseObject((String) current);
                                if (obj != null) {
                                    current = obj.get(part);
                                }
                                else {
                                    current = null;
                                }
                            }
                            catch (Exception e) {
                                current = null;
                            }
                        }
                        else {
                            current = null;
                        }
                    }
                    catch (Exception e) {
                        current = null;
                    }
                }
                if (cache != null) {
                    cache.put(prefixStr, current);
                }
            }
        }
        return current;
    }

    /**
     * 从列表中随机不重复选取 n 个元素。通过随机 n 个索引实现，避免全量 shuffle，减少比较与移动。
     * @param list 源列表，不可为 null
     * @param n 需要选取的个数
     * @param <T> 元素类型
     * @return 选取后的新列表；若 n >= list.size() 返回 list 的拷贝；若 list 为空返回空列表
     */
    public static <T> List<T> randomSample(List<T> list, int n) {
        if (list == null || list.isEmpty()) {
            return new ArrayList<>();
        }
        int size = list.size();
        if (n >= size) {
            return new ArrayList<>(list);
        }
        int[] indices = new int[size];
        for (int i = 0; i < size; i++) {
            indices[i] = i;
        }
        Random r = ThreadLocalRandom.current();
        for (int i = 0; i < n; i++) {
            int j = i + r.nextInt(size - i);
            int t = indices[i];
            indices[i] = indices[j];
            indices[j] = t;
        }
        List<T> result = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            result.add(list.get(indices[i]));
        }
        return result;
    }

    /**
     * 反射查找字段对象
     * @param clazz 类对象
     * @param fieldName 字段名
     * @return 字段对象或null
     */
    private static Field getField(Class<?> clazz, String fieldName) {
        if (clazz == null)
            return null;
        Class<?> current = clazz;
        while (current != null) {
            try {
                return current.getDeclaredField(fieldName);
            }
            catch (NoSuchFieldException e) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

}
