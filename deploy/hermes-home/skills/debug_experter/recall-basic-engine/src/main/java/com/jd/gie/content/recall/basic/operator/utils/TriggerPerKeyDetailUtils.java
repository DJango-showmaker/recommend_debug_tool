package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerPerKeyDetailConfig;
import com.jd.gie.content.recall.basic.operator.third.TriggerPerKeySegmentConfig;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 按 triggerPerKeyDetailConfig 对单 key 的召回列表做分段取数、排序/抽样、合并及截断。
 */
public final class TriggerPerKeyDetailUtils {

    private TriggerPerKeyDetailUtils() {
    }

    /**
     * 对 items 应用分段配置，再按 triggerCountPerKey 截断。 config 为 null 或 segments 为空时，仅按
     * triggerCountPerKey 截断（不改变顺序）。
     */
    public static List<BasicRecallItem> applyTriggerPerKeyDetailConfig(List<BasicRecallItem> items,
            TriggerPerKeyDetailConfig config, int triggerCountPerKey) {
        if (items == null) {
            return new ArrayList<>();
        }
        if (config == null || CollectionUtils.isEmpty(config.getSegments())) {
            return truncateByCount(items, triggerCountPerKey);
        }
        List<List<BasicRecallItem>> segmentResults = new ArrayList<>(config.getSegments().size());
        for (TriggerPerKeySegmentConfig segment : config.getSegments()) {
            List<BasicRecallItem> segmentList = processSegment(items, segment);
            if (!segmentList.isEmpty()) {
                segmentResults.add(segmentList);
            }
        }
        List<BasicRecallItem> merged;
        if (segmentResults.isEmpty()) {
            merged = new ArrayList<>();
        }
        else if ("snake".equals(config.getMergeStrategy())) {
            merged = RecallMergeUtils.snakeMergeLists(segmentResults);
        }
        else {
            merged = new ArrayList<>();
            for (List<BasicRecallItem> seg : segmentResults) {
                merged.addAll(seg);
            }
        }
        return truncateByCount(merged, triggerCountPerKey);
    }

    /**
     * 解析 1-based range [from, to]，并限制在 [1, size] 内，返回 0-based [start, end]。 若 range 无效或
     * from > to 则 end < start，调用方用此表示空区间。
     */
    static int[] parseRange(List<Integer> range, int size) {
        int[] result = new int[] { 0, -1 };
        if (size <= 0 || range == null || range.size() < 2) {
            return result;
        }
        int from = range.get(0) == null ? 1 : range.get(0);
        int to = range.get(1) == null ? size : range.get(1);
        from = Math.max(1, Math.min(from, size));
        to = Math.max(1, Math.min(to, size));
        if (from > to) {
            return result;
        }
        result[0] = from - 1;
        result[1] = to - 1;
        return result;
    }

    private static List<BasicRecallItem> processSegment(List<BasicRecallItem> items,
            TriggerPerKeySegmentConfig segment) {
        int size = items.size();
        int[] startEnd = parseRange(segment.getRange(), size);
        int start = startEnd[0];
        int end = startEnd[1];
        if (end < start) {
            return new ArrayList<>();
        }
        List<BasicRecallItem> sublist = new ArrayList<>(items.subList(start, end + 1));
        if (sublist.isEmpty()) {
            return sublist;
        }
        int num = segment.getNum() == null || segment.getNum() <= 0 ? sublist.size() : segment.getNum();
        num = Math.min(num, sublist.size());
        String sort = segment.getSort();
        if ("random".equals(sort)) {
            return DataUtils.randomSample(sublist, num);
        }
        if ("rank".equals(sort)) {
            Collections.sort(sublist);
            return new ArrayList<>(sublist.subList(0, num));
        }
        // index 或未知策略：保持原序
        return new ArrayList<>(sublist.subList(0, num));
    }

    private static List<BasicRecallItem> truncateByCount(List<BasicRecallItem> list, int triggerCountPerKey) {
        if (list == null) {
            return new ArrayList<>();
        }
        if (triggerCountPerKey <= 0 || list.size() <= triggerCountPerKey) {
            return new ArrayList<>(list);
        }
        return new ArrayList<>(list.subList(0, triggerCountPerKey));
    }

}
