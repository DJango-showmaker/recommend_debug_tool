package com.jd.gie.content.recall.basic.operator.utils;

import cn.hutool.core.map.MapBuilder;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.MvelHelper;
import one.util.streamex.IntStreamEx;
import org.mvel2.MVEL;

import java.io.Serializable;
import java.util.*;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;

public class ScorerUtils {

    public static void transItemMatchScore(Serializable scoreCompiledExpr, ProcessContext processContext,
            MaterialItems items) {
        if (scoreCompiledExpr == null) {
            return;
        }
        List<Map<String, Object>> itemCtxList = items.data().stream().map(x -> {
            BasicRecallItem item = x.getFieldValue(brBasicRecallItem);
            return MvelHelper.createMvelContext(processContext,
                    MapBuilder.<String, Object>create(new HashMap<>(5)).put("item", item));
        }).collect(Collectors.toList());

        IntStreamEx.range(items.data().size()).forEach(idx -> {
            SimpleDoc doc = items.data().get(idx);
            Map<String, Object> itemCtx = itemCtxList.get(idx);
            BasicRecallItem item = doc.getFieldValue(brBasicRecallItem);
            item.matchScore(NumberUtils.parseDouble(MVEL.executeExpression(scoreCompiledExpr, itemCtx)));
        });
    }

    public static List<BasicRecallItem> groupByIdAndSumValueScoreSort(List<BasicRecallItem> items) {
        if (items == null || items.isEmpty()) {
            return Collections.emptyList();
        }

        // 按 recallItemId 分组
        Map<String, List<BasicRecallItem>> groupMap = items.stream()
            .filter(item -> item.recallItemId() != null)
            .collect(Collectors.groupingBy(BasicRecallItem::recallItemId));

        List<BasicRecallItem> result = new ArrayList<>();
        // 每个 recallItemId 分组内，对 valueScore 求和
        for (Map.Entry<String, List<BasicRecallItem>> entry : groupMap.entrySet()) {
            List<BasicRecallItem> groupItems = entry.getValue();

            double sumValueScore = groupItems.stream()
                .map(BasicRecallItem::valueScore)
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .sum();

            BasicRecallItem merged = groupItems.get(0);
            merged.rankScore(sumValueScore);
            result.add(merged);
        }

        // 按“聚合后的 valueScore 总和倒序排序
        result.sort(Comparator
            .comparing(item -> ((BasicRecallItem) item).rankScore(), Comparator.nullsLast(Double::compareTo))
            .reversed());

        return result;
    }

}
