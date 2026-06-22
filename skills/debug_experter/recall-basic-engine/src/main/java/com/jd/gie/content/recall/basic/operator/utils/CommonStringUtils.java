package com.jd.gie.content.recall.basic.operator.utils;

import one.util.streamex.IntStreamEx;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

public class CommonStringUtils {

    public static List<String> multiFormat(String source, List<Object> template, Map<String, ?> map, boolean ignoreNull,
            UnaryOperator<String> func) {
        if (CollectionUtils.isEmpty(template) || MapUtils.isEmpty(map)) {
            return Collections.singletonList(source);
        }
        else {
            List<StringBuilder> sbList = new ArrayList<>();
            sbList.add(new StringBuilder());
            for (Object obj : template) {
                if (obj instanceof String) {
                    appendStringBuilderList(sbList, (String) obj);
                }
                else {
                    int[] index = (int[]) obj;
                    String s = source.substring(index[0], index[1]);
                    if (map.containsKey(s)) {
                        Object value = map.get(s);
                        if (value instanceof List) {
                            List<?> tempList = (List<?>) value;
                            sbList = copyStringBuilderList(sbList, tempList.size());
                            for (Object temp : (List<?>) value) {
                                String newValue = func.apply(temp.toString());
                                if (newValue == null) {
                                    if (ignoreNull) {
                                        appendStringBuilderList(sbList, '{' + s + '}');
                                    }
                                    else {
                                        appendStringBuilderList(sbList, "");
                                    }
                                }
                                else {
                                    appendStringBuilderList(sbList, newValue);
                                }
                            }
                        }
                    }
                    else {
                        appendStringBuilderList(sbList, '{' + s + '}');
                    }
                }
            }
            return sbList.stream().map(StringBuilder::toString).collect(Collectors.toList());
        }
    }

    private static void appendStringBuilderList(List<StringBuilder> sbList, String str) {
        if (CollectionUtils.isEmpty(sbList)) {
            return;
        }
        sbList.forEach(x -> x.append(str));
    }

    private static List<StringBuilder> copyStringBuilderList(List<StringBuilder> sbList, int n) {
        if (n <= 1) {
            return sbList;
        }
        if (!CollectionUtils.isEmpty(sbList)) {
            List<StringBuilder> expandList = new ArrayList<>(sbList.size() * n);
            expandList.addAll(sbList);
            for (int i = 1; i < n; i++) {
                expandList.addAll(sbList.stream().map(StringBuilder::new).collect(Collectors.toList()));
            }
            return expandList;
        }
        else {
            return IntStreamEx.of(n).mapToObj(x -> new StringBuilder()).collect(Collectors.toList());
        }
    }

}
