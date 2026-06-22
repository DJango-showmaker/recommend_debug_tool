package com.jd.gie.content.recall.basic.operator.third;

import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.data.JimDBValuePatternFormat;
import com.jd.gie.content.recall.basic.operator.utils.MonitorUtils;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.gie.framework.common.util.Opt16;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brTriggerItem;

@Slf4j
public class TransTriggerDimensionJimDBInvoker extends CommonKKVJimDBInvoker {

    private boolean random;

    private boolean needSort;

    public TransTriggerDimensionJimDBInvoker() {
    }

    public TransTriggerDimensionJimDBInvoker(String jimDbSource, BasicRecallInvokeParam basicInvokeParam) {
        super(jimDbSource, basicInvokeParam);
        random = "random".equals(basicInvokeParam.triggerSortStrategy());
        needSort = "rank".equals(basicInvokeParam.triggerSortStrategy());
    }

    @Override
    @NotNull
    protected Map<String, MatchDocs<SimpleDoc>> getStrTypedSourceMatchDocs(String[] keys) {
        // triggerKey换维度
        List<String> values = getStrValues(keys);
        if (values == null) {
            return Maps.newHashMap();
        }
        Map<String, List<TriggerItem>> itemListMap;
        if (basicInvokeParam.triggerCount() > 0) {
            itemListMap = new HashMap<>(basicInvokeParam.triggerCount());
        }
        else {
            itemListMap = new HashMap<>(values.size() * 10);
        }
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("parse use random:%s rank:%s", random, needSort);
        }
        int totalCount = 0;
        int dupCount = 0;
        int expectedRowCount = 0;
        for (int idx = 0; idx < values.size(); idx++) {
            String poolIdKey = Opt16.ofNullable(basicInvokeParam.poolIdKey()).orElse(ConstantsConfig.POOL_ID);
            TriggerItem sourceItem = basicInvokeParam.triggerSourceMap().get(keys[idx]);
            String str = values.get(idx);
            Double triggerScore = Opt16.ofNullable(sourceItem).map(TriggerItem::triggerScore).orElse(0.0);
            String poolId = Opt16.ofNullable(sourceItem)
                .map(TriggerItem::poolId)
                .orElse((String) basicInvokeParam.source().get(poolIdKey));
            String jimKey = keys[idx];
            Map<String, Object> source = mergeSource(jimKey, idx);
            if (str != null) {
                MatchDocs<SimpleDoc> temp = parseOneJimValue(str, type, jimKey, source, null, expectedRowCount);
                expectedRowCount = temp.size();
                int tempIdx = idx;
                Set<String> dupKeySet = new HashSet<>();
                List<TriggerItem> tempList = temp.getData()
                    .stream()
                    .map(x -> convertTriggerFromRow(x, keys[tempIdx], triggerScore, poolId))
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
                List<TriggerItem> newItems = tempList.stream()
                    .filter(x -> dupKeySet.add(x.triggerKey()))
                    .collect(Collectors.toList());
                dupCount += tempList.size() - newItems.size();
                if (basicInvokeParam.triggerCount() > 0) {
                    totalCount += tempList.size();
                    itemListMap.put(jimKey, tempList);
                    if (!random && !needSort && totalCount > basicInvokeParam.triggerCount()) {
                        break;
                    }
                }
                else {
                    itemListMap.put(jimKey, tempList);
                }
            }
        }
        MonitorUtils.reportCommonCountMonitor(dupCount, dupJimResultCountPhaseFirstUmpKey);
        return itemListMap.entrySet()
            .stream()
            .collect(Collectors.toMap(Map.Entry::getKey, o -> MatchDocs.toMatchDocs(
                    o.getValue().stream().map(t -> new SimpleDoc(brTriggerItem, t)).collect(Collectors.toList()))));
    }

    @Override
    protected Opt16<MatchDocs<SimpleDoc>> responseProcess(Opt16<MatchDocs<SimpleDoc>> optData) {
        if (!optData.isPresent()) {
            return optData;
        }
        List<SimpleDoc> itemList = optData.get().getData();
        if (basicInvokeParam.triggerCount() > 0 && itemList.size() > basicInvokeParam.triggerCount()) {
            if (random) {
                itemList = selectRandomItems(itemList, basicInvokeParam.triggerCount());
            }
            else if (needSort) {
                itemList.sort(Comparator.nullsLast(Comparator.comparingDouble(o -> ((TriggerItem) o).triggerScore()))
                    .reversed());
                if ("asc".equals(basicInvokeParam.recallConfig().getSortDirection())) {
                    itemList.sort(Comparator
                        .comparingDouble(x -> x.<TriggerItem>getFieldValue(brTriggerItem).triggerScore()));
                }
                else if ("desc".equals(basicInvokeParam.recallConfig().getSortDirection())) {
                    itemList.sort(Comparator
                        .<SimpleDoc>comparingDouble(x -> x.<TriggerItem>getFieldValue(brTriggerItem).triggerScore())
                        .reversed());
                }
                else {
                    itemList.sort(Comparator
                        .<SimpleDoc>comparingDouble(x -> x.<TriggerItem>getFieldValue(brTriggerItem).triggerScore())
                        .reversed());
                }
                itemList = itemList.subList(0, basicInvokeParam.triggerCount());
            }
            else {
                itemList = itemList.subList(0, basicInvokeParam.triggerCount());
            }
        }
        return Opt16.ofNullable(MatchDocs.toMatchDocs(itemList));
    }

    protected TriggerItem convertTriggerFromRow(SimpleDoc doc, String jimKey, double triggerScore, String poolId) {
        JimDBValuePatternFormat format = basicInvokeParam.valuePatternFormat();
        if (format == null) {
            return null;
        }
        return new TriggerItem().jimKey(jimKey)
            .triggerKey(doc.getFieldValue(format.getIdName()))
            .type(getType())
            .triggerType(getTriggerType())
            .poolId(poolId)
            .triggerScore((triggerScore));
    }

    private List<SimpleDoc> selectRandomItems(List<SimpleDoc> itemList, int count) {
        if (count >= itemList.size()) {
            return itemList;
        }
        Set<Integer> selectedIndexes = new HashSet<>();
        List<SimpleDoc> selectedItems = new ArrayList<>(count);
        while (selectedIndexes.size() < count) {
            int index = ThreadLocalRandom.current().nextInt(itemList.size());
            if (selectedIndexes.add(index)) {
                selectedItems.add(itemList.get(index));
            }
        }

        return selectedItems;
    }

}
