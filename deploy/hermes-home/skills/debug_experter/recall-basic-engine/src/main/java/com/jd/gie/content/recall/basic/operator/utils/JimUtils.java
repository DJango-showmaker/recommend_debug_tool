package com.jd.gie.content.recall.basic.operator.utils;

import cn.hutool.core.util.StrUtil;
import com.jd.gie.content.recall.basic.model.data.JimDBValuePatternFormat;
import com.jd.ninen.graphengine.core.utils.StringUtils;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Slf4j
public class JimUtils {

    public static JimDBValuePatternFormat parseValuePattern(String pattern) {
        // "valuePattern": "brTriggerId:brTriggerScore,authorId,type,xxx,;",
        if (StringUtils.isEmpty(pattern)) {
            return null;
        }
        int size = pattern.length();
        int idx = pattern.indexOf(':');
        JimDBValuePatternFormat format = new JimDBValuePatternFormat();
        setRowSep(pattern, format);
        if (idx == -1) {
            // no config id col name
            format.setIdSep(null);
            setFieldSep(pattern, format);
            String fieldsPart;
            if (format.getRowSep() == null) {
                fieldsPart = pattern;
            }
            else {
                fieldsPart = pattern.substring(0, size - 1);
            }
            List<String> fieldColNames = StrUtil.split(fieldsPart, format.getFieldSep(), true, false);
            format.setFieldColumns(fieldColNames);
            format.setIdName(null);
            return format;
        }
        String idColName = pattern.substring(0, idx);
        String fieldsPart;
        if (format.getRowSep() == null) {
            fieldsPart = pattern.substring(idx + 1);
        }
        else {
            fieldsPart = pattern.substring(idx + 1, size - 1);
        }
        List<String> fieldColumns = new ArrayList<>();
        setFieldSep(fieldsPart, format);
        if (StringUtils.isNotBlank(fieldsPart)) {
            String[] fieldColumnsArray = fieldsPart.split(format.getFieldSep());
            fieldColumns = Arrays.asList(fieldColumnsArray);
        }

        format.setIdSep(":");
        format.setFieldColumns(fieldColumns);
        format.setIdName(idColName);
        return format;
    }

    private static void setFieldSep(String pattern, JimDBValuePatternFormat format) {
        String sep = null;
        for (int i = 0; i < pattern.length(); i++) {
            char currentChar = pattern.charAt(i);
            if (!Character.isLetterOrDigit(currentChar) && currentChar != '_') {
                sep = String.valueOf(currentChar);
                break;
            }
        }
        // default field sep
        format.setFieldSep(Objects.requireNonNullElse(sep, ","));
    }

    private static void setRowSep(String pattern, JimDBValuePatternFormat format) {
        char currentChar = pattern.charAt(pattern.length() - 1);
        if (!Character.isLetterOrDigit(currentChar) && currentChar != '_') {
            format.setRowSep(String.valueOf(currentChar));
        }
        else {
            format.setRowSep(null);
        }
    }

}
