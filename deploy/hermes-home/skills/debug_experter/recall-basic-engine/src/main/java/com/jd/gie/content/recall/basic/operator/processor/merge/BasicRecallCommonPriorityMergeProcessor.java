package com.jd.gie.content.recall.basic.operator.processor.merge;

import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.NumberUtil;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.utils.BizCounterLogUtils;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.graphengine.core.utils.StringUtils;
import com.jd.rec.anyflow.GraphDependency;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.queue.CircularFifoQueue;

import java.util.*;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;

@Slf4j
@Data
public class BasicRecallCommonPriorityMergeProcessor extends FlowProcessor {

    protected boolean needMatchNameList;

    protected boolean needKeyList;

    protected String sortDirection;

    protected String mergeMode;

    protected Map<Integer, Integer> priorityMergeMap;

    // 合并之后的截断数
    protected Integer mergeTopN;

    // @MultiDepend(type = MaterialItems.class, essential = EssentialLevel.ESSENTIAL)
    // private List<InputData<MaterialItems>> multiRecallData;
    //
    // @MultiEmit(type = MaterialItems.class)
    // private List<OutputData<MaterialItems>> outputData;

    private CommonRecallConfig recallConfig;

    protected boolean dataSetUp() {
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            vertex.getAnonymousDependency(i).getTarget().declareType(MaterialItems.class);
        }

        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        return processorConfig;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        Map<String, Object> processorConfig = (Map<String, Object>) config;
        needMatchNameList = "true".equals(processorConfig.getOrDefault(ConstantsConfig.NEED_MATCH_NAME_LIST, ""));
        needKeyList = "true".equals(processorConfig.getOrDefault(ConstantsConfig.NEED_KEY_LIST, ""));
        sortDirection = (String) processorConfig.getOrDefault(ConstantsConfig.SORT_DIRECTION, null);
        mergeMode = (String) processorConfig.get(ConstantsConfig.MERGE_MODE);
        mergeTopN = NumberUtil
            .parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.MERGE_TOP_N, "-1")));
        Map<String, Integer> tempMap = (Map<String, Integer>) processorConfig
            .getOrDefault(ConstantsConfig.PRIORITY_MERGE_CONFIG, null);
        if (tempMap != null) {
            priorityMergeMap = tempMap.entrySet()
                .stream()
                .collect(Collectors.toMap(o -> NumberUtil.parseInt(o.getKey()), Map.Entry::getValue));
        }
        else {
            priorityMergeMap = new HashMap<>();
        }
        return true;
    }

    @Override
    public int doProcess() {
        MaterialItems items = mergerByPriority();
        // 统计合并后各 matchName 的剩余个数
        logMergedMatchNameCount(items);
        return emitOutputData(items, 0, MaterialItems.class, items.getOutputCount());
    }

    protected MaterialItems mergerByPriority() {
        // 按优先级合并，若某一路缺少优先级，默认为最低优先级 优先级值越低认为优先级越高
        PriorityQueue<Pair<Integer, List<List<BasicRecallItem>>>> dsQueue = new PriorityQueue<>((v1, v2) -> {
            int leftPriority = v1.getKey();
            int rightPriority = v2.getKey();
            return Integer.compare(rightPriority, leftPriority);
        });

        List<MaterialItems> depList = new ArrayList<>();
        int dataCount = 0;
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            GraphDependency dependency = vertex.getAnonymousDependency(i);
            MaterialItems items = dependency.getTarget().getValue(MaterialItems.class);
            if (items == null || items.data() == null || items.data().isEmpty()) {
                if (log.isInfoEnabled()) {
                    LogUtil.warn("recall empty road {}, targetName:{}", i, dependency.getTarget().getName());
                }
            }
            else {
                depList.add(items);
                dataCount += items.data().size();
            }
        }
        TraceUtils.addTraceLog("input item count:{}", dataCount);
        Map<Integer, List<List<BasicRecallItem>>> groupItems = depList.stream()
            .collect(Collectors.groupingBy(this::getRecallPriority,
                    Collectors.mapping(x -> x.data()
                        .stream()
                        .map(o -> (BasicRecallItem) o.getFieldValue(brBasicRecallItem))
                        .collect(Collectors.toList()), Collectors.toList())));

        for (Map.Entry<Integer, List<List<BasicRecallItem>>> entry : groupItems.entrySet()) {
            dsQueue.add(Pair.of(entry.getKey(), entry.getValue()));
        }
        List<BasicRecallItem> result = mergeByPriorityCount(dsQueue);
        return MaterialItems.fromBasicRecallItems(result);
    }

    protected void sortItemListInplace(List<BasicRecallItem> itemList) {
        if (CollectionUtils.isEmpty(itemList)) {
            return;
        }
        if ("asc".equals(sortDirection)) {
            itemList.sort(Comparator.comparingDouble(BasicRecallItem::matchScore));
        }
        else {
            itemList.sort(Comparator.<BasicRecallItem>comparingDouble(BasicRecallItem::matchScore).reversed());
        }
    }

    protected List<BasicRecallItem> mergeByPriorityCount(
            PriorityQueue<Pair<Integer, List<List<BasicRecallItem>>>> dsQueue) {
        int totalCount = dsQueue.stream().flatMap(x -> x.getValue().stream()).mapToInt(List::size).sum();
        Map<String, Integer> dupMap = new LinkedHashMap<>(totalCount);
        List<BasicRecallItem> resultList = new ArrayList<>(totalCount);
        while (!dsQueue.isEmpty()) {
            Pair<Integer, List<List<BasicRecallItem>>> ele = dsQueue.poll();
            int targetCount = priorityMergeMap.getOrDefault(ele.getKey(), Integer.MAX_VALUE);
            if (targetCount == -1) {
                targetCount = Integer.MAX_VALUE;
            }
            int incCount = 0;
            if (StringUtils.isEmpty(mergeMode) || "index".equals(mergeMode)) {
                List<List<BasicRecallItem>> dsList = ele.getValue();
                for (List<BasicRecallItem> entyList : dsList) {
                    for (BasicRecallItem item : entyList) {
                        addSelfMatchList(item);
                        String uniqueKey = getUniqueKey(item);
                        if (dupMap.containsKey(uniqueKey)) {
                            mergeBasicRecallItemInfo(resultList.get(dupMap.get(uniqueKey)), item, false);
                        }
                        else {
                            resultList.add(item);
                            dupMap.put(uniqueKey, resultList.size() - 1);
                            incCount++;
                        }
                        if (incCount >= targetCount) {
                            break;
                        }
                        if (mergeTopN > 0 && dupMap.size() >= mergeTopN) {
                            break;
                        }
                    }
                }
            }
            else if ("globalSort".equals(mergeMode)) {
                List<BasicRecallItem> recallItemList = ele.getValue()
                    .stream()
                    .flatMap(Collection::stream)
                    .collect(Collectors.toList());
                sortItemListInplace(recallItemList);
                for (BasicRecallItem item : recallItemList) {
                    addSelfMatchList(item);
                    String uniqueKey = getUniqueKey(item);
                    if (dupMap.containsKey(uniqueKey)) {
                        mergeBasicRecallItemInfo(resultList.get(dupMap.get(uniqueKey)), item, true);
                    }
                    else {
                        resultList.add(item);
                        dupMap.put(uniqueKey, resultList.size() - 1);
                        incCount++;
                    }
                    if (incCount >= targetCount) {
                        break;
                    }
                    if (mergeTopN > 0 && dupMap.size() >= mergeTopN) {
                        break;
                    }
                }
            }
            else if ("snake".equals(mergeMode)) {
                List<List<BasicRecallItem>> dsList = ele.getValue();
                Queue<Pair<Integer, List<BasicRecallItem>>> queue = new CircularFifoQueue<>(dsList.size());
                dsList.forEach(x -> {
                    if ("asc".equals(sortDirection)) {
                        x.sort(Comparator.comparingDouble(BasicRecallItem::matchScore));
                    }
                    else if ("desc".equals(sortDirection)) {
                        x.sort(Comparator.<BasicRecallItem>comparingDouble(BasicRecallItem::matchScore).reversed());
                    }
                    queue.add(Pair.of(0, x));
                });
                while (!queue.isEmpty()) {
                    Pair<Integer, List<BasicRecallItem>> data = queue.poll();
                    int rowIdx = data.getKey();
                    List<BasicRecallItem> itemList = data.getValue();
                    if (rowIdx < itemList.size()) {
                        BasicRecallItem item = itemList.get(rowIdx);
                        addSelfMatchList(item);
                        String uniqueKey = getUniqueKey(item);
                        if (dupMap.containsKey(uniqueKey)) {
                            mergeBasicRecallItemInfo(resultList.get(dupMap.get(uniqueKey)), item, false);
                        }
                        else {
                            resultList.add(item);
                            dupMap.put(uniqueKey, resultList.size() - 1);
                            incCount++;
                        }
                        if (incCount >= targetCount) {
                            break;
                        }
                        if (mergeTopN > 0 && dupMap.size() >= mergeTopN) {
                            break;
                        }
                        if (rowIdx + 1 < itemList.size()) {
                            queue.offer(Pair.of(rowIdx + 1, itemList));
                        }
                    }
                }
            }
            LogUtil.info("fetch priority {} count {}", ele.getKey(), incCount);
            if (mergeTopN > 0 && resultList.size() >= mergeTopN) {
                break;
            }
        }
        return resultList;
    }

    protected void addSelfMatchList(BasicRecallItem item) {
        if (needMatchNameList || TraceUtils.isTraceDebug()) {
            if (item.matchNameList() == null) {
                item.matchNameList(new ArrayList<>());
            }
            item.matchNameList().add(item.matchName());
        }
        if (needKeyList || TraceUtils.isTraceDebug()) {
            if (item.keyList() == null) {
                item.keyList(new ArrayList<>());
            }
            item.keyList().add(item.jimKey());
        }
    }

    protected void mergeBasicRecallItemInfo(BasicRecallItem savedItem, BasicRecallItem ignoredItem, boolean needSort) {
        if (savedItem != null && ignoredItem != null) {
            if (needSort && savedItem.matchPriority().equals(ignoredItem.matchPriority())) {
                double savedScore = savedItem.matchScore();
                double ignoredScore = ignoredItem.matchScore();
                if ("asc".equals(sortDirection)) {
                    savedItem.matchScore(Math.min(savedScore, ignoredScore));
                }
                else {
                    savedItem.matchScore(Math.max(savedScore, ignoredScore));
                }
            }
            if (needMatchNameList || TraceUtils.isTraceDebug()) {
                if (savedItem.matchNameList() == null) {
                    savedItem.matchNameList(new ArrayList<>());
                }
                savedItem.matchNameList().add(ignoredItem.matchName());
            }
            if (needKeyList || TraceUtils.isTraceDebug()) {
                if (savedItem.keyList() == null) {
                    savedItem.keyList(new ArrayList<>());
                }
                savedItem.keyList().add(ignoredItem.jimKey());
            }
        }
    }

    protected int getRecallPriority(MaterialItems items) {
        BasicRecallItem item = items.data().get(0).getFieldValue(brBasicRecallItem);
        return item.matchPriority();
    }

    protected String getUniqueKey(BasicRecallItem item) {
        return item.recallItemKey();
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.MERGE;
    }

    /**
     * 统计合并后各 matchName 的剩余个数
     */
    protected void logMergedMatchNameCount(MaterialItems items) {
        if (items == null || items.data() == null || items.data().isEmpty()) {
            return;
        }
        try {
            java.util.Map<String, Integer> matchNameCountMap = new java.util.HashMap<>();
            items.data().forEach(doc -> {
                BasicRecallItem item = doc.getFieldValue(brBasicRecallItem);
                BizCounterLogUtils.logMergedMatchNameList(item.matchNameList());
                if (item != null && item.matchName() != null) {
                    matchNameCountMap.merge(item.matchName(), 1, Integer::sum);
                }
            });
            BizCounterLogUtils.logMergedMatchNameCount(matchNameCountMap);
        }
        catch (Exception e) {
            LogUtil.error("统计 matchName 数量失败", e);
        }
    }

}
