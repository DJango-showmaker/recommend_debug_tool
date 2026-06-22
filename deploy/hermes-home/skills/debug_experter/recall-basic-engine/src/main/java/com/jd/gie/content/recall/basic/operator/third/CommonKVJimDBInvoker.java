package com.jd.gie.content.recall.basic.operator.third;

import cn.hutool.core.lang.Pair;
import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.framework.common.util.Opt16;
import lombok.extern.slf4j.Slf4j;
import org.apache.arrow.flatbuf.Int;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.*;

@Slf4j
public class CommonKVJimDBInvoker extends CommonJimDBInvoker {

    private boolean needSort;

    private boolean randomSort;

    public CommonKVJimDBInvoker() {
    }

    public CommonKVJimDBInvoker(String jimDbSource, BasicRecallInvokeParam basicInvokeParam) {
        super(jimDbSource, basicInvokeParam);
        needSort = "rank".equals(basicInvokeParam.recallSortStrategy());
        randomSort = "random".equals(basicInvokeParam.recallSortStrategy());
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("parse use random:%s rank:%s", randomSort, needSort);
        }
    }

    @Override
    protected Map<String, MatchDocs<SimpleDoc>> getStrTypedSourceMatchDocs(String[] keys) {
        List<String> values = getStrValues(keys);
        if (values == null) {
            return Maps.newHashMap();
        }
        Map<String, List<BasicRecallItem>> itemListMap = new HashMap<>(values.size());
        int dupCount = 0;
        int emptyJimKeyCount = 0;
        int expectedRowCount = 0;
        ExposureUtils.ExposureFilterStats stats = new ExposureUtils.ExposureFilterStats();
        for (int i = 0; i < keys.length; i++) {
            String str = values.get(i);
            String jimKey = keys[i];
            Map<String, Object> source = mergeSource(jimKey, i);
            if (Objects.nonNull(str)) {
                Pair<List<BasicRecallItem>, Integer> result = parseRecallItem(str, jimKey, source, i, null, stats,
                        expectedRowCount);
                expectedRowCount = result.getKey().size();
                itemListMap.put(jimKey, result.getKey());
                dupCount += result.getValue();
            }
            else {
                emptyJimKeyCount++;
            }
        }
        LogUtil.info("exposure filter stats context={} content={} author={} sku={} ext={}",
                stats.getContentFilterContext(), stats.getContentFilterCount(), stats.getAuthorFilterCount(),
                stats.getSkuFilterCount(), stats.getExtFieldFilterCount());
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("recall result itemKey dup phase 1 count:{}", dupCount);
            TraceUtils.addTraceLog("request jim key empty ratio:{}", emptyJimKeyCount / keys.length * 100);
        }
        MonitorUtils.reportCommonCountMonitor(emptyJimKeyCount / keys.length * 100, getJimKeyEmptyRatioUmpKey);
        MonitorUtils.reportCommonCountMonitor(dupCount, dupJimResultCountPhaseFirstUmpKey);
        return itemListMap.entrySet()
            .stream()
            .collect(Collectors.toMap(Map.Entry::getKey, o -> MatchDocs.toMatchDocs(
                    o.getValue().stream().map(this::constructRecallItemSimpleDoc).collect(Collectors.toList()))));
    }

    private SimpleDoc constructRecallItemSimpleDoc(BasicRecallItem item) {
        SimpleDoc doc = new SimpleDoc();
        JimInvokeResultParseUtils.patchRecallConfigValue(item, basicInvokeParam);
        item.matchPriority(basicInvokeParam.matchPriority());
        item.matchName(basicInvokeParam.matchName());
        doc.setFieldValue(brBasicRecallItem, item);
        return doc;
    }

    protected Map<String, MatchDocs<SimpleDoc>> getHashTypedSourceMatchDocs(String[] queryKeys) {
        if (queryKeys == null) {
            return Maps.newHashMap();
        }
        Map<String, Map<String, String>> values = getHashValues(queryKeys);
        int dupCount = 0;
        int emptyJimKeyCount = 0;
        Map<String, List<BasicRecallItem>> itemListMap = new HashMap<>(values.size());
        ExposureUtils.ExposureFilterStats stats = new ExposureUtils.ExposureFilterStats();
        for (int i = 0; i < queryKeys.length; i++) {
            String jimKey = queryKeys[i];
            if (!values.containsKey(queryKeys[i])) {
                emptyJimKeyCount++;
                continue;
            }
            List<BasicRecallItem> tempItems = new ArrayList<>(values.get(jimKey).size() * 2);
            for (Map.Entry<String, String> entry : values.get(jimKey).entrySet()) {
                Map<String, Object> source = mergeSource(jimKey, i);
                Pair<List<BasicRecallItem>, Integer> result = parseRecallItem(entry.getValue(), jimKey, source, i, null,
                        stats, 1);
                dupCount += result.getValue();
                tempItems.addAll(result.getKey());
            }
            itemListMap.put(jimKey, tempItems);
        }
        LogUtil.info("exposure filter stats context={} content={} author={} sku={} ext={}",
                stats.getContentFilterContext(), stats.getContentFilterCount(), stats.getAuthorFilterCount(),
                stats.getSkuFilterCount(), stats.getExtFieldFilterCount());
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("recall result itemKey dup phase 1 count:{}", dupCount);
            TraceUtils.addTraceLog("request jim key empty ratio:{}", emptyJimKeyCount / queryKeys.length * 100);
        }
        MonitorUtils.reportCommonCountMonitor(emptyJimKeyCount / queryKeys.length * 100, getJimKeyEmptyRatioUmpKey);
        MonitorUtils.reportCommonCountMonitor(dupCount, dupJimResultCountPhaseFirstUmpKey);
        return itemListMap.entrySet()
            .stream()
            .collect(Collectors.toMap(Map.Entry::getKey, o -> MatchDocs.toMatchDocs(
                    o.getValue().stream().map(this::constructRecallItemSimpleDoc).collect(Collectors.toList()))));
    }

    private Pair<List<BasicRecallItem>, Integer> parseRecallItem(String valStr, String jimKey,
            Map<String, Object> source, int idx, Set<String> dupSet, ExposureUtils.ExposureFilterStats stats,
            int expectedRowCount) {
        MatchDocs<SimpleDoc> temp = parseOneJimValue(valStr, type, jimKey, source, dupSet, expectedRowCount);
        if (temp == null || temp.getData().isEmpty()) {
            return Pair.of(new ArrayList<>(), 0);
        }
        List<BasicRecallItem> items = new ArrayList<>(temp.getData().size() * 2);
        int dupCount = 0;
        for (SimpleDoc doc : temp.getData()) {
            boolean dupFlag = convertFromRow(doc, jimKey, 1.0, idx, dupSet, items);
            dupCount += dupFlag ? 1 : 0;
        }
        List<BasicRecallItem> result = ExposureUtils.filter(basicInvokeParam.processContext(), items,
                basicInvokeParam.recallConfig().isRecallFilterByContent(),
                basicInvokeParam.recallConfig().isRecallFilterByAuthor(),
                basicInvokeParam.recallConfig().isRecallFilterBySku(),
                basicInvokeParam.recallConfig().getRecallFilterExtFields(), basicInvokeParam.recallConfig(), stats);
        return Pair.of(result, dupCount);
    }

    @Override
    protected Opt16<MatchDocs<SimpleDoc>> responseProcess(Opt16<MatchDocs<SimpleDoc>> optData) {
        if (!optData.isPresent()) {
            return optData;
        }

        List<SimpleDoc> itemList = optData.get().getData();
        List<BasicRecallItem> dupedList = dupJimDBItems(itemList, brBasicRecallItem);
        MonitorUtils.reportCommonCountMonitor(dupedList.size(), responseCountBeforeTruncateUmpKey);

        if (randomSort) {
            Collections.shuffle(dupedList); // 随机打乱顺序
        }
        if (basicInvokeParam.matchCount() > 0 && dupedList.size() > basicInvokeParam.matchCount()) {
            if (needSort) {
                if ("asc".equals(basicInvokeParam.recallConfig().getSortDirection())) {
                    dupedList.sort(Comparator.comparingDouble(BasicRecallItem::matchScore));
                }
                else if ("desc".equals(basicInvokeParam.recallConfig().getSortDirection())) {
                    dupedList.sort(Comparator.<BasicRecallItem>comparingDouble(BasicRecallItem::matchScore).reversed());
                }
                else {
                    dupedList.sort(Comparator.<BasicRecallItem>comparingDouble(BasicRecallItem::matchScore).reversed());
                }
            }
            dupedList = dupedList.subList(0, basicInvokeParam.matchCount());
        }
        List<SimpleDoc> newItems = dupedList.stream().map(this::convertItemToLocalDoc).collect(Collectors.toList());
        return Opt16.ofNullable(MatchDocs.toMatchDocs(newItems));
    }

    @Override
    protected boolean convertFromRow(SimpleDoc doc, String jimKey, double triggerScore, int tempIdx,
            Set<String> dupKeySet, List<BasicRecallItem> result) {
        String itemId = doc.getId();
        String subItemId = doc.getFieldValue(brSubItemId);
        String itemKey = itemId;
        if (subItemId != null) {
            itemKey = itemId + "_" + subItemId;
        }
        if (dupKeySet != null && dupKeySet.add(itemKey)) {
            return true;
        }
        BasicRecallItem item = new BasicRecallItem().recallItemId(itemId).subItemId(subItemId).recallItemKey(itemKey);

        Map<String, Object> rowSource;
        if (basicInvokeParam.rowSource() != null && tempIdx < basicInvokeParam.rowSource().size()) {
            rowSource = basicInvokeParam.rowSource().get(tempIdx);
        }
        else {
            rowSource = null;
        }
        item.setFieldValue(brSkuType, doc.getFieldValue(brSkuType));
        item.jimKey(jimKey)
            .authorId(getRecallAuthorId(doc, rowSource))
            .type(doc.getType())
            .poolId(getRecallItemPoolId(doc, rowSource))
            .valueScore(Objects.requireNonNullElse(doc.getFieldValue(brValueScore), 0.0))
            .matchScore(getRecallMatchScore(doc, triggerScore));
        item.setFieldValue(brSkuType, doc.getFieldValue(brSkuType));
        JimInvokeResultParseUtils.FillRecallItemExtraInfo(item, basicInvokeParam, doc, rowSource);
        result.add(item);
        return false;
    }

    private double getRecallMatchScore(SimpleDoc doc, double triggerScore) {
        Double valueScore = doc.<Double>getFieldValue(brValueScore);
        if (valueScore != null) {
            return valueScore * triggerScore;
        }
        else {
            return 0.0;
        }
    }

    private String getRecallAuthorId(SimpleDoc doc, Map<String, Object> rowSource) {
        String authorId = doc.getFieldValue(brAuthorId);
        if (authorId == null && rowSource != null) {
            if (rowSource.containsKey("authorId")) {
                return rowSource.get("authorId").toString();
            }
            else {
                return null;
            }
        }
        else {
            return authorId;
        }
    }

    private String getRecallItemPoolId(SimpleDoc doc, Map<String, Object> rowSource) {
        String poolId = getRecallPoolId(basicInvokeParam.source(), rowSource);
        if (poolId == null) {
            return getPoolIdFromRow(doc);
        }
        else {
            return poolId;
        }
    }

}
