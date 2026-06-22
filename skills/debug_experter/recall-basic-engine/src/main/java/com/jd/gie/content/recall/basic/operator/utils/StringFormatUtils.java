package com.jd.gie.content.recall.basic.operator.utils;

import cn.hutool.core.util.StrUtil;
import com.google.common.collect.Maps;
import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.data.JimDBValuePatternFormat;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.enums.Type;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;

import java.util.*;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.*;

@Slf4j
public class StringFormatUtils {

    public static List<String> format(String source, List<Object> template, Map<String, ?> map, boolean ignoreNull,
            UnaryOperator<String> func, List<Map<String, Object>> sourceMapList) {
        if (CollectionUtils.isEmpty(template) || MapUtils.isEmpty(map)) {
            return Collections.singletonList(source);
        }
        else {
            List<List<String>> valSegList = new ArrayList<>(template.size());
            List<String> sourceKeys = new ArrayList<>(template.size());
            for (Object obj : template) {
                if (obj instanceof String) {
                    valSegList.add(Collections.singletonList((String) obj));
                    sourceKeys.add(null);
                }
                else {
                    int[] index = (int[]) obj;
                    String s = source.substring(index[0], index[1]);
                    sourceKeys.add(s);
                    if (map.containsKey(s)) {
                        Object tempVal = parsePlaceHolderValue(map.get(s));
                        if (tempVal != null) {
                            if (tempVal instanceof Collection) {
                                if (tempVal instanceof List) {
                                    List<?> srcList = (List<?>) tempVal;
                                    List<String> strList = new ArrayList<>(srcList.size());
                                    for (Object item : srcList) {
                                        strList.add(item.toString());
                                    }
                                    valSegList.add(strList);
                                }
                                else {
                                    throw new RuntimeException(
                                            "not support type " + tempVal.getClass().getSimpleName());
                                }
                            }
                            else {
                                valSegList.add(Collections.singletonList(func.apply(StrUtil.toStringOrNull(tempVal))));
                            }
                        }
                        else {
                            if (ignoreNull) {
                                valSegList.add(Collections.singletonList('{' + s + '}'));
                            }
                            else {
                                valSegList.add(Collections.singletonList(""));
                            }
                        }
                    }
                    else {
                        valSegList.add(Collections.singletonList('{' + s + '}'));
                    }
                }
            }
            return formatSegList(valSegList, sourceKeys, sourceMapList);
        }
    }

    private static Object parsePlaceHolderValue(Object obj) {
        Object value = obj;
        if (obj instanceof Opt16) {
            if (!((Opt16<?>) obj).isPresent()) {
                return null;
            }
            value = ((Opt16<?>) obj).get();
        }

        if (value instanceof String) {
            String temp = (String) value;
            if (temp.contains(",")) {
                return StrUtil.split((String) value, ",", true, true);
            }
            else if (temp.contains(";")) {
                return StrUtil.split((String) value, ";", true, true);
            }
            else {
                return value;
            }
        }
        else {
            return value;
        }
    }

    private static List<String> formatSegList(List<List<String>> valSegList, List<String> sourceKeys,
            List<Map<String, Object>> sourceMapList) {
        if (valSegList.size() != sourceKeys.size()) {
            throw new RuntimeException(
                    "format key input size not equal " + valSegList.size() + " " + sourceKeys.size());
        }
        List<String> results = new ArrayList<>(valSegList.size());
        concatStrSegList(valSegList, sourceKeys, 0, new HashMap<>(sourceKeys.size()), new StringBuilder(), results,
                sourceMapList);
        return results;
    }

    private static void concatStrSegList(List<List<String>> valSegList, List<String> sourceKeys, int idx,
            Map<String, Object> source, StringBuilder sb, List<String> results,
            List<Map<String, Object>> sourceMapList) {
        if (idx == valSegList.size()) {
            results.add(sb.toString());
            sourceMapList.add(new HashMap<>(source));
            return;
        }
        List<String> segList = valSegList.get(idx);
        String sourceKey = sourceKeys.get(idx);
        int sbLenBefore = sb.length();
        for (String str : segList) {
            sb.append(str);
            if (sourceKey != null) {
                source.put(sourceKey, str);
            }
            concatStrSegList(valSegList, sourceKeys, idx + 1, source, sb, results, sourceMapList);
            sb.setLength(sbLenBefore);
            if (sourceKey != null) {
                source.remove(sourceKey);
            }
        }
    }

    public static String simpleFormat(String source, List<Object> template, Object itemId,
            ProcessContext processContext) {
        if (CollectionUtils.isEmpty(template)) {
            return source;
        }
        else {
            StringBuilder sb = new StringBuilder();
            for (Object obj : template) {
                if (obj instanceof String) {
                    sb.append(obj);
                }
                else {
                    int[] index = (int[]) obj;
                    String s = source.substring(index[0], index[1]);
                    Object tempVal;
                    if (s.equals(ConstantsConfig.ITEM_ATTR_ITEM_ID)) {
                        tempVal = itemId;
                    }
                    else {
                        tempVal = RequestUtils.getContextData(processContext, s);
                    }
                    if (tempVal != null) {
                        Object parsedVal = parsePlaceHolderValue(tempVal);
                        if (parsedVal != null) {
                            if (tempVal instanceof Collection) {
                                throw new RuntimeException("not support type " + tempVal.getClass().getSimpleName());
                            }
                            else {
                                sb.append(parsedVal);
                            }
                        }
                        else {
                            sb.append('{');
                            sb.append(s);
                            sb.append('}');
                        }
                    }
                    else {
                        sb.append('{');
                        sb.append(s);
                        sb.append('}');
                    }
                }
            }
            return sb.toString();
        }
    }

}
