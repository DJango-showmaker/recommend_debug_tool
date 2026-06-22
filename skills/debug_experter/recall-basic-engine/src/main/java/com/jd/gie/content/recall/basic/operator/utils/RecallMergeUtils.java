package com.jd.gie.content.recall.basic.operator.utils;

import cn.hutool.core.lang.Pair;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

public final class RecallMergeUtils {

    private RecallMergeUtils() {
    }

    public static <T> List<T> snakeMergeLists(List<List<T>> lists) {
        if (lists == null || lists.isEmpty()) {
            return new ArrayList<>();
        }
        int totalSize = lists.stream().mapToInt(List::size).sum();
        List<T> result = new ArrayList<>(totalSize);
        Queue<Pair<Integer, List<T>>> queue = new ArrayDeque<>(lists.size());
        for (List<T> list : lists) {
            if (list != null && !list.isEmpty()) {
                queue.add(Pair.of(0, list));
            }
        }
        while (!queue.isEmpty()) {
            Pair<Integer, List<T>> data = queue.poll();
            int rowIdx = data.getKey();
            List<T> itemList = data.getValue();
            if (rowIdx < itemList.size()) {
                result.add(itemList.get(rowIdx));
                if (rowIdx + 1 < itemList.size()) {
                    queue.offer(Pair.of(rowIdx + 1, itemList));
                }
            }
        }
        return result;
    }

}
