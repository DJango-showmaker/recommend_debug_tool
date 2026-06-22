package com.jd.gie.content.recall.basic.operator.utils;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class CamelCaseUtils {

    private static final char SEPARATOR = '_';

    /**
     * 驼峰转下划线命名
     * <p>
     * 严格模式：如果字符串中不包含大写字母（即已经是下划线风格或全小写），则不进行转换直接返回
     * </p>
     */
    public static String toUnderlineName(String s) {
        if (s == null) {
            return null;
        }

        // 严格检查：如果不包含大写字母，说明已经是下划线风格或者全小写，直接返回
        boolean hasUpperCase = false;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isUpperCase(s.charAt(i))) {
                hasUpperCase = true;
                break;
            }
        }
        if (!hasUpperCase) {
            return s;
        }

        StringBuilder sb = new StringBuilder();
        boolean upperCase = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);

            boolean nextUpperCase = true;

            if (i < (s.length() - 1)) {
                nextUpperCase = Character.isUpperCase(s.charAt(i + 1));
            }

            if ((i >= 0) && Character.isUpperCase(c)) {
                if (!upperCase || !nextUpperCase) {
                    if (i > 0)
                        sb.append(SEPARATOR);
                }
                upperCase = true;
            }
            else {
                upperCase = false;
            }

            sb.append(Character.toLowerCase(c));
        }

        return sb.toString();
    }

    /**
     * 下划线转驼峰命名
     * <p>
     * 严格模式：要求必须是标准的下划线命名风格 1. 不能以下划线开头或结尾 2. 不能包含连续下划线 3. 不能包含大写字母 (标准的 snake_case 是全小写的)
     * </p>
     */
    public static String toCamelCase(String s) {
        if (s == null) {
            return null;
        }

        // 严格检查
        if (s.startsWith(String.valueOf(SEPARATOR)) || s.endsWith(String.valueOf(SEPARATOR))) {
            return s; // 下划线开头或结尾，不处理
        }
        if (s.contains(String.valueOf(SEPARATOR) + SEPARATOR)) {
            return s; // 包含连续下划线，不处理
        }

        boolean hasUpperCase = false;
        boolean hasSeparator = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isUpperCase(c)) {
                hasUpperCase = true;
            }
            if (c == SEPARATOR) {
                hasSeparator = true;
            }
        }

        if (hasUpperCase) {
            return s; // 包含大写字母，说明可能是驼峰或混合风格，不处理
        }

        if (!hasSeparator) {
            return s; // 没有下划线，不需要转换
        }

        s = s.toLowerCase();

        StringBuilder sb = new StringBuilder(s.length());
        boolean upperCase = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);

            if (c == SEPARATOR) {
                upperCase = true;
            }
            else if (upperCase) {
                sb.append(Character.toUpperCase(c));
                upperCase = false;
            }
            else {
                sb.append(c);
            }
        }

        return sb.toString();
    }

    /**
     * 下划线转驼峰命名 (首字母大写)
     */
    public static String toCapitalizeCamelCase(String s) {
        if (s == null) {
            return null;
        }
        s = toCamelCase(s);
        // 如果转换后结果与原字符串相同（说明没进行转换），则需要考虑是否仅仅是首字母大写的情况
        // 但根据需求，如果不是标准下划线风格，就不应该动。
        // 这里需要注意：如果 toCamelCase 返回了原字符串（例如 _id），
        // 那么 toCapitalizeCamelCase 是否应该强行首字母大写？
        // 通常来说，这个方法是建立在 toCamelCase 成功基础上的。
        // 为了安全起见，我们只对首字母进行大写处理。
        return s.substring(0, 1).toUpperCase() + s.substring(1);
    }

    /**
     * Map key 下划线转驼峰命名
     */
    public static <V> Map<String, V> formatMapKeyToCamelCase(Map<String, V> map) {
        if (map == null || map.isEmpty()) {
            return map;
        }

        Map<String, V> newMap = new HashMap<>(map.size());

        Set<String> keySet = map.keySet();
        for (String key : keySet) {
            String newKey = toCamelCase(key);
            newMap.put(newKey, map.get(key));
        }

        return newMap;
    }

    /**
     * Map key 驼峰转下划线命名
     */
    public static <V> Map<String, V> formatMapKeyToUnderlineName(Map<String, V> map) {
        if (map == null || map.isEmpty()) {
            return map;
        }

        Map<String, V> newMap = new HashMap<>(map.size());

        Set<String> keySet = map.keySet();
        for (String key : keySet) {
            String newKey = toUnderlineName(key);
            newMap.put(newKey, map.get(key));
        }

        return newMap;
    }

}