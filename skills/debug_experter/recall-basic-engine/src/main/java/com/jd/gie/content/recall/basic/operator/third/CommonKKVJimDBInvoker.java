package com.jd.gie.content.recall.basic.operator.third;

import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.utils.DataUtils;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.framework.common.util.Opt16;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.*;

@Slf4j
public class CommonKKVJimDBInvoker extends CommonJimDBInvoker {

    private boolean needSort;

    public CommonKKVJimDBInvoker() {
    }

    public CommonKKVJimDBInvoker(String jimDbSource, BasicRecallInvokeParam basicInvokeParam) {
        super(jimDbSource, basicInvokeParam);
        needSort = "rank".equals(basicInvokeParam.recallSortStrategy());
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("parse use rank:%s", needSort);
        }
    }

    @Override
    protected void addSourceValue(Map<String, Object> valueMap, String key, SimpleDoc doc) {
        super.addSourceValue(valueMap, key, doc);
        if (doc != null) {
            if (doc.getFieldValue(brTriggerItem) != null) {
                basicInvokeParam.triggerSourceMap().put(key, doc.getFieldValue(brTriggerItem));
            }
        }
    }

    @Override
    public List<SimpleDoc> getContextDataItems() {
        return basicInvokeParam.triggerItems().data();
    }

    @Override
    @NotNull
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
        Set<String> dupKeySet = new HashSet<>(64);
        for (int i = 0; i < keys.length; i++) {
            String str = values.get(i);
            TriggerItem triggerItem = basicInvokeParam.triggerSourceMap().get(keys[i]);
            double triggerScore = triggerItem != null
                    ? (triggerItem.triggerScore() == null ? 0.0 : triggerItem.triggerScore()) : 0.0;
            String jimKey = keys[i];
            Map<String, Object> source = mergeSource(jimKey, i);
            if (Objects.nonNull(str)) {
                MatchDocs<SimpleDoc> temp = parseOneJimValue(str, type, jimKey, source, null, expectedRowCount);
                expectedRowCount = temp.size();
                List<BasicRecallItem> items = new ArrayList<>(temp.size() * 2);
                for (SimpleDoc doc : temp.getData()) {
                    boolean dupFlag = convertFromRow(doc, keys[i], triggerScore, i, dupKeySet, items);
                    dupCount += dupFlag ? 1 : 0;
                }
                items = ExposureUtils.filter(basicInvokeParam.processContext(), items,
                        basicInvokeParam.recallConfig().isRecallFilterByContent(),
                        basicInvokeParam.recallConfig().isRecallFilterByAuthor(),
                        basicInvokeParam.recallConfig().isRecallFilterBySku(),
                        basicInvokeParam.recallConfig().getRecallFilterExtFields(), basicInvokeParam.recallConfig(),
                        stats);
                List<BasicRecallItem> tempResult;
                if (basicInvokeParam.triggerPerKeyDetailConfig() != null
                        && basicInvokeParam.triggerPerKeyDetailConfig().getSegments() != null
                        && !basicInvokeParam.triggerPerKeyDetailConfig().getSegments().isEmpty()) {
                    tempResult = TriggerPerKeyDetailUtils.applyTriggerPerKeyDetailConfig(items,
                            basicInvokeParam.triggerPerKeyDetailConfig(), basicInvokeParam.triggerCountPerKey());
                    itemListMap.put(keys[i], tempResult);
                }
                else if (basicInvokeParam.triggerCountPerKey() > 0
                        && items.size() >= basicInvokeParam.triggerCountPerKey()) {
                    int n = basicInvokeParam.triggerCountPerKey();
                    String perKeySortStrategy = basicInvokeParam.triggerCountPerKeySortStrategy();
                    if ("random".equals(perKeySortStrategy)) {
                        tempResult = DataUtils.randomSample(items, n);
                    }
                    else if ("rank".equals(perKeySortStrategy)) {
                        Collections.sort(items);
                        tempResult = items.subList(0, n);
                    }
                    else {
                        // 未配置：保持原逻辑，按 needSort 决定是否排序后取前 N
                        if (needSort) {
                            Collections.sort(items);
                        }
                        tempResult = items.subList(0, n);
                    }
                    itemListMap.put(keys[i], tempResult);
                }
                else {
                    itemListMap.put(keys[i], items);
                }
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
            .collect(Collectors.toMap(Map.Entry::getKey, o -> MatchDocs.toMatchDocs(o.getValue().stream().map(t -> {
                SimpleDoc r = new SimpleDoc();
                JimInvokeResultParseUtils.patchRecallConfigValue(t, basicInvokeParam);
                t.matchPriority(basicInvokeParam.matchPriority());
                t.matchName(basicInvokeParam.matchName());
                r.setFieldValue(brBasicRecallItem, t);
                return r;
            }).collect(Collectors.toList()))));
    }

    @Override
    protected Opt16<MatchDocs<SimpleDoc>> responseProcess(Opt16<MatchDocs<SimpleDoc>> optData) {
        if (!optData.isPresent()) {
            return optData;
        }
        List<SimpleDoc> itemList = optData.get().getData();
        List<BasicRecallItem> items = dupJimDBItems(itemList, brBasicRecallItem);
        MonitorUtils.reportCommonCountMonitor(items.size(), responseCountBeforeTruncateUmpKey);

        if (basicInvokeParam.matchCount() > 0 && items.size() > basicInvokeParam.matchCount()) {
            if (needSort) {
                if ("asc".equals(basicInvokeParam.recallConfig().getSortDirection())) {
                    items.sort(Comparator.comparingDouble(BasicRecallItem::matchScore));
                }
                else if ("desc".equals(basicInvokeParam.recallConfig().getSortDirection())) {
                    items.sort(Comparator.<BasicRecallItem>comparingDouble(BasicRecallItem::matchScore).reversed());
                }
                else if ("groupBySumDesc".equals(basicInvokeParam.recallConfig().getSortDirection())) {
                    items = ScorerUtils.groupByIdAndSumValueScoreSort(items);
                }
                else if ("snake".equals(basicInvokeParam.recallConfig().getSortDirection())) {
                    Map<String, List<BasicRecallItem>> perKeyItems = new LinkedHashMap<>();
                    for (BasicRecallItem item : items) {
                        perKeyItems.computeIfAbsent(item.jimKey(), k -> new ArrayList<>()).add(item);
                    }
                    items = RecallMergeUtils.snakeMergeLists(new ArrayList<>(perKeyItems.values()));
                }
                else {
                    items.sort(Comparator.<BasicRecallItem>comparingDouble(BasicRecallItem::matchScore).reversed());
                }
            }
            items = items.subList(0, basicInvokeParam.matchCount());
        }
        List<SimpleDoc> newItems = items.stream().map(this::convertItemToLocalDoc).collect(Collectors.toList());
        return Opt16.ofNullable(MatchDocs.toMatchDocs(newItems));
    }

    @Override
    protected boolean convertFromRow(SimpleDoc doc, String jimKey, double triggerScore, int tempIdx,
            Set<String> dupKeySet, List<BasicRecallItem> result) {
        String itemKey = doc.getId();
        String subItemId = doc.getFieldValue(brSubItemId);
        TriggerItem triggerItem = basicInvokeParam.triggerSourceMap().get(jimKey);
        if (subItemId == null && triggerItem != null && triggerItem.triggerType() == TriggerType.SKU) {
            subItemId = triggerItem.triggerKey();
        }
        if (subItemId != null) {
            itemKey = itemKey + "_" + subItemId;
        }
        if (dupKeySet != null && !dupKeySet.add(itemKey)) {
            return true;
        }
        BasicRecallItem item = new BasicRecallItem();
        item.recallItemId(doc.getId()).subItemId(subItemId).recallItemKey(itemKey);
        if (triggerItem != null && triggerItem.triggerType() == TriggerType.AUTHOR) {
            item.authorId(triggerItem.triggerKey());
        }

        item.jimKey(jimKey)
            .authorId(getRecallAuthorId(doc, triggerItem))
            .type(doc.getType())
            .poolId(getTriggerPoolId(jimKey, tempIdx, doc))
            .valueScore(getRecallScore(doc))
            .triggerItem(triggerItem)
            .matchScore(getRecallMatchScore(doc, triggerScore));

        item.setFieldValue(brSkuType, doc.getFieldValue(brSkuType));
        Map<String, Object> rowSource = null;
        if (basicInvokeParam.rowSource() != null && tempIdx < basicInvokeParam.rowSource().size()) {
            rowSource = basicInvokeParam.rowSource().get(tempIdx);
        }
        JimInvokeResultParseUtils.FillRecallItemExtraInfo(item, basicInvokeParam, doc, rowSource);
        result.add(item);
        return false;
    }

    private String getRecallAuthorId(SimpleDoc doc, TriggerItem triggerItem) {
        String authorId = doc.getFieldValue(brAuthorId);
        if (authorId == null && triggerItem != null) {
            if (TriggerType.AUTHOR == triggerItem.triggerType()) {
                return triggerItem.triggerKey();
            }
            else {
                return null;
            }
        }
        else {
            return authorId;
        }
    }

    private String getTriggerPoolId(String jimKey, int tempIdx, SimpleDoc doc) {
        String poolId = basicInvokeParam.triggerSourceMap().get(jimKey).poolId();
        if (poolId == null) {
            Map<String, Object> tempRowSource = null;
            if (basicInvokeParam.keySourceMap() != null) {
                tempRowSource = basicInvokeParam.keySourceMap().get(jimKey);
            }
            if (tempRowSource == null && basicInvokeParam.rowSource() != null
                    && tempIdx < basicInvokeParam.rowSource().size()) {
                tempRowSource = basicInvokeParam.rowSource().get(tempIdx);
            }
            poolId = super.getRecallPoolId(basicInvokeParam.source(), tempRowSource);
        }
        if (poolId == null) {
            return getPoolIdFromRow(doc);
        }
        return poolId;
    }

    private double getRecallScore(SimpleDoc doc) {
        Double score = doc.<Double>getFieldValue(brValueScore);
        if (score == null) {
            return 0.0;
        }
        return score;
    }

    private double getRecallMatchScore(SimpleDoc doc, double triggerScore) {
        Double valueScore = doc.<Double>getFieldValue(brValueScore);
        if (basicInvokeParam.recallConfig() != null && basicInvokeParam.recallConfig().isUseTriggerScore()) {
            if (valueScore == null) {
                return 0.0;
            }
            else {
                return valueScore * triggerScore;
            }
        }
        else {
            return valueScore == null ? 0.0 : valueScore;
        }
    }

}
