package com.jd.gie.content.recall.basic.operator.utils;

import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Slf4j
public class StrUtils {

    public static List<String> splitByChar(String sourceStr, Character delimiter) {
        if (sourceStr.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> output = new ArrayList<>(4);
        splitByChar(sourceStr, delimiter, output);
        return output;
    }

    public static void splitByChar(String sourceStr, Character delimiter, List<String> output) {
        if (sourceStr.isEmpty()) {
            return;
        }
        int start = 0;
        int len = sourceStr.length();
        for (int i = 0; i <= len; i++) {
            if (i == len || sourceStr.charAt(i) == delimiter) {
                output.add(sourceStr.substring(start, i));
                start = i + 1;
            }
        }
    }

    public static List<String> splitByStr(String sourceStr, String sep) {
        return splitByStr(sourceStr, sep, 4);
    }

    public static List<String> splitByStr(String sourceStr, String sep, int expectedSize) {
        if (sourceStr.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> output = new ArrayList<>(Math.max(expectedSize, 4));
        splitByStr(sourceStr, sep, output);
        return output;
    }

    public static void splitByStr(String sourceStr, String sep, List<String> output) {
        if (sourceStr.isEmpty()) {
            return;
        }
        if (sep.length() == 1) {
            splitByChar(sourceStr, sep.charAt(0), output);
            return;
        }
        int start = 0;
        int len = sourceStr.length();
        int delimLen = sep.length();
        while (true) {
            int idx = sourceStr.indexOf(sep, start);
            if (idx == -1) {
                output.add(sourceStr.substring(start, len));
                break;
            }
            output.add(sourceStr.substring(start, idx));
            start = idx + delimLen;
        }
    }

}
