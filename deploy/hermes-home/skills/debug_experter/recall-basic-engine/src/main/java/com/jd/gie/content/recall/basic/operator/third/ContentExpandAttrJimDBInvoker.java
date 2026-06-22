package com.jd.gie.content.recall.basic.operator.third;

import cn.hutool.core.util.StrUtil;
import cn.hutool.log.Log;
import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.data.JimDBValuePatternFormat;
import com.jd.gie.content.recall.basic.operator.utils.ExposureUtils;
import com.jd.gie.content.recall.basic.operator.utils.JimInvokeResultParseUtils;
import com.jd.gie.content.recall.basic.operator.utils.MonitorUtils;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.gie.framework.common.config.enums.Type;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.ninen.graphengine.core.utils.StringUtils;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.*;

@Slf4j
public class ContentExpandAttrJimDBInvoker extends CommonJimDBInvoker {

    private boolean needSort;

    private boolean randomSort;

    public ContentExpandAttrJimDBInvoker() {
    }

    public ContentExpandAttrJimDBInvoker(String jimDbSource, BasicRecallInvokeParam basicInvokeParam) {
        super(jimDbSource, basicInvokeParam);
        needSort = "rank".equals(basicInvokeParam.recallSortStrategy());
        randomSort = "random".equals(basicInvokeParam.recallSortStrategy());
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("parse use random:%s rank:%s", randomSort, needSort);
        }
    }

    @Override
    public List<SimpleDoc> getContextDataItems() {
        return basicInvokeParam.recallItems().data();
    }

    @Override
    protected void addSourceValue(Map<String, Object> valueMap, String key, SimpleDoc doc) {
        super.addSourceValue(valueMap, key, doc);
        if (doc != null) {
            basicInvokeParam.recallItemSourceMap().put(key, doc.getFieldValue(brBasicRecallItem));
        }
    }

    @Override
    @NotNull
    protected Map<String, MatchDocs<SimpleDoc>> getStrTypedSourceMatchDocs(String[] keys) {
        List<String> values = getStrValues(keys);
        if (values == null) {
            return Maps.newHashMap();
        }
        Map<String, List<BasicRecallItem>> itemListMap;
        if (basicInvokeParam.triggerCountPerKey() > 0) {
            itemListMap = new HashMap<>(values.size() * basicInvokeParam.triggerCountPerKey());
        }
        else {
            itemListMap = new HashMap<>(values.size() * 10);
        }
        int totalCount = 0;
        int dupCount = 0;
        int emptyJimKeyCount = 0;
        int expectedRowCount = 0;
        ExposureUtils.ExposureFilterStats stats = new ExposureUtils.ExposureFilterStats();
        Set<String> dupKeySet = new HashSet<>();
        for (int i = 0; i < keys.length; i++) {
            String str = values.get(i);
            BasicRecallItem itemSource = basicInvokeParam.recallItemSourceMap().get(keys[i]);
            double baseScore = 0.0;
            if (itemSource != null) {
                baseScore = itemSource.matchScore();
            }
            Map<String, Object> source = mergeSource(keys[i], i);
            if (Objects.nonNull(str)) {
                if (randomSort) {
                    List<BasicRecallItem> tempList = randomSelectExpandAttrResult(str, type, source, baseScore, keys[i],
                            basicInvokeParam.triggerCountPerKey(), i, dupKeySet);
                    tempList = ExposureUtils.filter(basicInvokeParam.processContext(), tempList,
                            basicInvokeParam.recallConfig().isRecallFilterByContent(),
                            basicInvokeParam.recallConfig().isRecallFilterByAuthor(),
                            basicInvokeParam.recallConfig().isRecallFilterBySku(),
                            basicInvokeParam.recallConfig().getRecallFilterExtFields(), basicInvokeParam.recallConfig(),
                            stats);
                    totalCount += tempList.size();
                    itemListMap.put(keys[i], tempList);
                }
                else {
                    MatchDocs<SimpleDoc> temp = parseOneJimValue(str, type, keys[i], source, null, expectedRowCount);
                    expectedRowCount = temp.size();
                    List<BasicRecallItem> items = new ArrayList<>(temp.getData().size() * 2);
                    for (SimpleDoc doc : temp.getData()) {
                        boolean dupFlag = convertFromRow(doc, keys[i], baseScore, i, dupKeySet, items);
                        dupCount += dupFlag ? 1 : 0;
                    }
                    items = ExposureUtils.filter(basicInvokeParam.processContext(), items,
                            basicInvokeParam.recallConfig().isRecallFilterByContent(),
                            basicInvokeParam.recallConfig().isRecallFilterByAuthor(),
                            basicInvokeParam.recallConfig().isRecallFilterBySku(),
                            basicInvokeParam.recallConfig().getRecallFilterExtFields(), basicInvokeParam.recallConfig(),
                            stats);
                    if (basicInvokeParam.triggerCountPerKey() > 0
                            && temp.size() > basicInvokeParam.triggerCountPerKey()) {
                        if (needSort) {
                            Collections.sort(items);
                        }
                        items = items.subList(0, basicInvokeParam.triggerCountPerKey());
                    }
                    totalCount += items.size();
                    itemListMap.put(keys[i], items);
                }
            }
            else {
                emptyJimKeyCount++;
            }
            if ((!needSort) && basicInvokeParam.matchCount() > 0 && totalCount > basicInvokeParam.matchCount()) {
                break;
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
                SimpleDoc doc = new SimpleDoc();
                JimInvokeResultParseUtils.patchRecallConfigValue(t, basicInvokeParam);
                t.matchPriority(basicInvokeParam.matchPriority());
                t.matchName(basicInvokeParam.matchName());
                doc.setFieldValue(brBasicRecallItem, t);
                return doc;
            }).collect(Collectors.toList()))));
    }

    @Override
    protected Opt16<MatchDocs<SimpleDoc>> responseProcess(Opt16<MatchDocs<SimpleDoc>> optData) {
        if (!optData.isPresent()) {
            return optData;
        }
        List<SimpleDoc> itemList = optData.get().getData();
        List<BasicRecallItem> dupedList = dupJimDBItems(itemList, brBasicRecallItem);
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

    private List<BasicRecallItem> randomSelectExpandAttrResult(String valueStr, Type type, Map<String, Object> source,
            double baseScore, String jimKey, int topN, int jimKeyIdx, Set<String> dupKeySet) {
        // todo 随机选取topN 缺少真正意义上的去重
        JimDBValuePatternFormat format = basicInvokeParam.valuePatternFormat();
        if (format == null) {
            LogUtil.error("{} jim db value format null", ContextUtils.getNodeId());
            return Collections.emptyList();
        }
        if (StringUtils.isEmpty(valueStr)) {
            return Collections.emptyList();
        }
        List<String> rows = StrUtil.split(valueStr, format.getRowSep(), false, true);
        List<String> topNRows;
        List<SimpleDoc> data;
        if (topN > 0 && rows.size() > topN) {
            data = new ArrayList<>();
            Set<Integer> selectedIndexes = new HashSet<>();
            while (selectedIndexes.size() < topN) {
                int idx = ThreadLocalRandom.current().nextInt(rows.size());
                if (selectedIndexes.add(idx)) {
                    SimpleDoc doc = parseOneStrRow(rows.get(idx), format, type, jimKey, source, null);
                    if (doc != null) {
                        data.add(doc);
                    }
                }
            }
        }
        else {
            topNRows = rows;
            data = topNRows.stream()
                .map(x -> parseOneStrRow(x, format, type, jimKey, source, null))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        }
        List<BasicRecallItem> result = new ArrayList<>(data.size() * 2);
        for (SimpleDoc doc : data) {
            convertFromRow(doc, jimKey, baseScore, jimKeyIdx, dupKeySet, result);
        }
        return result;
    }

    @Override
    protected boolean convertFromRow(SimpleDoc doc, String jimKey, double baseScore, int tempIdx, Set<String> dupSet,
            List<BasicRecallItem> items) {
        BasicRecallItem recallItem = basicInvokeParam.recallItemSourceMap().get(jimKey);
        String itemKey = recallItem.recallItemId() + "_" + doc.getId();
        if (dupSet != null && !dupSet.add(itemKey)) {
            return true;
        }
        BasicRecallItem newItem = new BasicRecallItem().recallItemKey(itemKey);
        newItem.recallItemId(recallItem.recallItemId())
            .jimKey(jimKey)
            .subItemId(doc.getId())
            .type(recallItem.type())
            .authorId(Opt16.ofNullable(doc.<String>getFieldValue(brAuthorId)).orElseGet(recallItem::authorId))
            .poolId(recallItem.poolId())
            .valueScore(Objects.requireNonNullElse(doc.getFieldValue(brValueScore), recallItem.valueScore()))
            .matchScore(Objects.requireNonNullElse(doc.getFieldValue(brValueScore), recallItem.matchScore()))
            .matchPriority(getMatchPriority(recallItem))
            .matchName(getMatchName(recallItem))
            .triggerItem(recallItem.triggerItem());
        if (doc.getFieldValue(brSkuType) != null) {
            newItem.setFieldValue(brSkuType, doc.getFieldValue(brSkuType));
        }
        else {
            newItem.setFieldValue(brSkuType, recallItem.getFieldValue(brSkuType));
        }
        if (basicInvokeParam.recallConfig().isNeedDupExtData()) {
            newItem.extData().putAll(recallItem.extData());
        }
        items.add(newItem);
        return false;
    }

    private String getMatchName(BasicRecallItem sourceItem) {
        if (basicInvokeParam.recallConfig().getMatchName() != null) {
            return basicInvokeParam.recallConfig().getMatchName();
        }
        else {
            return sourceItem.matchName();
        }
    }

    private Integer getMatchPriority(BasicRecallItem sourceItem) {
        if (basicInvokeParam.recallConfig().getMatchPriority() != null) {
            return basicInvokeParam.recallConfig().getMatchPriority();
        }
        else {
            return sourceItem.matchPriority();
        }
    }

}
