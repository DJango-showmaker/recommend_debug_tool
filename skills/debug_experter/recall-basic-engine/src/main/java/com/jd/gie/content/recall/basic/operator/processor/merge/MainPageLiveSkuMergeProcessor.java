package com.jd.gie.content.recall.basic.operator.processor.merge;

import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.NumberUtil;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.processor.inf.IMergeProcessor;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.content.recall.basic.operator.utils.BizCounterLogUtils;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.ninen.graphengine.core.utils.StringUtils;
import com.jd.rec.anyflow.GraphDependency;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.queue.CircularFifoQueue;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;

@Slf4j
@Data
public class MainPageLiveSkuMergeProcessor extends FlowProcessor implements IMergeProcessor {

    protected boolean needMatchNameList;

    protected boolean needKeyList;

    protected String mergeMode;

    protected Integer mergeTopN;

    protected String mergeDimension;

    protected Integer mergeDimensionTopN;

    protected String distinctDimension;

    protected String distinctSortStrategy;

    private Map<String, Object> originConfig;

    private CommonRecallConfig recallConfig;

    protected boolean dataSetUp() {
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            vertex.getAnonymousDependency(i).getTarget().declareType(MaterialItems.class);
        }
        GraphDependency dep = vertex.getNamedDependency("live_sku_invalid_set");
        if (dep != null) {
            dep.getTarget().declareType(Set.class);
        }
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        Map<String, Object> duccConfig = (Map<String, Object>) config;
        this.originConfig = duccConfig;
        needMatchNameList = "true".equals(duccConfig.getOrDefault(ConstantsConfig.NEED_MATCH_NAME_LIST, ""));
        needKeyList = "true".equals(duccConfig.getOrDefault(ConstantsConfig.NEED_KEY_LIST, ""));
        mergeMode = (String) duccConfig.get(ConstantsConfig.MERGE_MODE);
        mergeTopN = NumberUtil.parseInt(String.valueOf(duccConfig.getOrDefault(ConstantsConfig.MERGE_TOP_N, "-1")));
        mergeDimension = (String) duccConfig.get(ConstantsConfig.MERGE_DIMENSION);
        mergeDimensionTopN = NumberUtil.parseInt((String) duccConfig.get(ConstantsConfig.MERGE_DIMENSION_TOP_N), -1);
        distinctDimension = (String) duccConfig.get(ConstantsConfig.DISTINCT_DIMENSION);
        distinctSortStrategy = (String) duccConfig.get(ConstantsConfig.DISTINCT_SORT_STRATEGY);
        return true;
    }

    @Override
    public int doProcess() {
        MaterialItems items = doMergeMultiRecall();
        // 统计合并后各 matchName 的剩余个数
        logMergedMatchNameCount(items);
        return emitOutputData(items, 0, MaterialItems.class, items.getOutputCount());
    }

    @Override
    public void beforeMergeResult(List<MaterialItems> recallLists) {
        if (!logBeforeMergeResult(this.originConfig)) {
            return;
        }
        PVLogInfoUtils.logAsync("beforeMerge", () -> {
            if (CollectionUtils.isNotEmpty(recallLists)) {
                int totalCount = IntStream.range(0, vertex.getAnonymousDependencySize()).map(x -> {
                    MaterialItems items = vertex.getAnonymousDependency(x).getValue(MaterialItems.class);
                    if (items == null || items.data() == null || items.data().isEmpty()) {
                        return 0;
                    }
                    else {
                        return items.data().size();
                    }
                }).sum();
                List<Object> recallTraceItemList = new ArrayList<>(totalCount);
                recallLists.forEach(t -> Opt16.ofNullable(t.data()).ifPresent(lst -> lst.forEach(e -> {
                    BasicRecallItem recallItem = e.getFieldValue(brBasicRecallItem);
                    PVLogInfoUtils.getContextPvLogItem().logBeforeMergeResult(recallTraceItemList, recallItem);
                })));
                return recallTraceItemList;
            }
            else {
                return Collections.emptyList();
            }
        });
    }

    @Override
    public void afterMergeResult(MaterialItems result) {
        if (!logAfterMergeResult(this.originConfig)) {
            return;
        }
        PVLogInfoUtils.logAsync("afterMerge", () -> {
            if (result != null && result.data() != null) {
                List<Object> recallTraceItemList = new ArrayList<>(result.data().size());
                result.data().forEach(t -> {
                    BasicRecallItem recallItem = t.getFieldValue(brBasicRecallItem);
                    PVLogInfoUtils.getContextPvLogItem().logAfterMergeResult(recallTraceItemList, recallItem);
                });
                return recallTraceItemList;
            }
            else {
                return Collections.emptyList();
            }
        });
    }

    @Override
    public MaterialItems mergeResult(List<MaterialItems> materialItemsList) {
        beforeMergeResult(materialItemsList);
        MaterialItems result = doMerge();
        afterMergeResult(result);
        return result;
    }

    private MaterialItems doMergeMultiRecall() {
        List<MaterialItems> recallLists = new ArrayList<>(vertex.getAnonymousDependencySize());
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            GraphDependency dependency = vertex.getAnonymousDependency(i);
            MaterialItems items = dependency.getTarget().getValue(MaterialItems.class);
            if (items != null && items.data() != null && !items.data().isEmpty()) {
                recallLists.add(items);
            }
        }
        return mergeResult(recallLists);
    }

    protected MaterialItems doMerge() {
        int totalCount = IntStream.range(0, vertex.getAnonymousDependencySize())
            .map(this::processAnonymousDependency)
            .sum();

        if (totalCount <= 0) {
            return new MaterialItems(Collections.emptyList());
        }

        Set<?> invalidItemKeys = Opt16.ofNullable(vertex.getNamedDependency("live_sku_invalid_set"))
            .<Set<?>>map(x -> x.getTarget().getValue())
            .orElse(null);
        Set<String> invalidRecallKeys = Opt16.ofNullable(invalidItemKeys)
            .map(x -> x.stream().map(Object::toString).collect(Collectors.toSet()))
            .orElse(Collections.emptySet());

        Map<String, BasicRecallItem> distinctMap = doDistinct(totalCount, invalidRecallKeys);
        TraceUtils.addTraceLog("after distinct " + totalCount + " " + distinctMap.size());
        Map<String, List<BasicRecallItem>> itemMap = new HashMap<>(distinctMap.size());
        PriorityQueue<Pair<String, Pair<List<BasicRecallItem>, Integer>>> itemQueue = new PriorityQueue<>(totalCount,
                (v1, v2) -> {
                    double scoreLeft = v1.getValue().getKey().get(v1.getValue().getValue()).matchScore();
                    double scoreRight = v2.getValue().getKey().get(v1.getValue().getValue()).matchScore();
                    return Double.compare(scoreRight, scoreLeft);
                });
        distinctMap.forEach((key, item) -> {
            String itemId;
            if ("contentId".equals(mergeDimension)) {
                itemId = item.recallItemId();
            }
            else {
                throw new RuntimeException("not support merge dimension " + mergeDimension);
            }
            if (itemMap.containsKey(itemId)) {
                itemMap.get(itemId).add(item);
            }
            else {
                List<BasicRecallItem> tempList = new ArrayList<>(10);
                tempList.add(item);
                itemMap.put(itemId, tempList);
            }
        });

        itemMap.forEach((key, value) -> {
            sortItemListInplace(value);
            itemQueue.add(Pair.of(key, Pair.of(value, 0)));
        });

        List<BasicRecallItem> result = mergeByQueue(itemQueue);
        return MaterialItems.fromBasicRecallItems(result);
    }

    private int processAnonymousDependency(int x) {
        MaterialItems items = vertex.getAnonymousDependency(x).getValue(MaterialItems.class);
        if (items == null || items.data() == null || items.data().isEmpty()) {
            LogUtil.info("recall empty road {}, targetName:{}", x,
                    vertex.getAnonymousDependency(x).getTarget().getName());
            return 0;
        }
        else {
            return items.data().size();
        }
    }

    private String getRecallMatchName(int x) {
        MaterialItems items = vertex.getAnonymousDependency(x).getValue(MaterialItems.class);
        if (items.data() == null || items.data().isEmpty()) {
            return null;
        }
        else {
            return items.data().get(0).<BasicRecallItem>getFieldValue(brBasicRecallItem).matchName();
        }
    }

    private Map<String, BasicRecallItem> doDistinct(int totalCount, Set<String> invalidItemKeySet) {
        Map<String, BasicRecallItem> distinctMap = new HashMap<>(totalCount);
        List<BasicRecallItem> invalidItemList = new ArrayList<>();
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            GraphDependency dependency = vertex.getAnonymousDependency(i);
            MaterialItems items = dependency.getTarget().getValue(MaterialItems.class);
            if (items != null && items.data() != null && !items.data().isEmpty()) {
                items.data().forEach(x -> {
                    BasicRecallItem item = x.getFieldValue(brBasicRecallItem);
                    if (invalidItemKeySet.contains(item.recallItemKey())) {
                        invalidItemList.add(item);
                        return;
                    }
                    String key = getDistinctKey(item);
                    addSelfMatchList(item);
                    addSelfDistinctInfo(item, item.recallItemKey());
                    if (distinctMap.containsKey(key)) {
                        if ("rank".equals(distinctSortStrategy)) {
                            if (distinctMap.get(key).matchScore() < item.matchScore()) {
                                BasicRecallItem oldItem = distinctMap.put(key, item);
                                mergeBasicRecallItemInfo(item, oldItem);
                                addDistinctListInfo(item, oldItem);
                            }
                            else {
                                BasicRecallItem oldItem = distinctMap.get(key);
                                mergeBasicRecallItemInfo(oldItem, item);
                                addDistinctListInfo(oldItem, item);
                            }
                        }
                        else {
                            throw new RuntimeException("not support distinct sort strategy " + distinctDimension);
                        }
                    }
                    else {
                        distinctMap.put(key, item);
                    }
                });
            }
        }
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("invalid recall item key: %s", invalidItemList.size());
        }
        return distinctMap;
    }

    private String getDistinctKey(BasicRecallItem item) {
        if ("sku".equals(distinctDimension)) {
            return item.subItemId() != null ? item.subItemId() : "";
        }
        else if ("content".equals(distinctDimension)) {
            return item.recallItemId();
        }
        else {
            throw new RuntimeException("not support distinct dimension " + distinctDimension);
        }
    }

    private void sortItemListInplace(List<BasicRecallItem> itemList) {
        if (CollectionUtils.isEmpty(itemList)) {
            return;
        }
        itemList.sort(Comparator.<BasicRecallItem>comparingDouble(BasicRecallItem::matchScore).reversed());
    }

    private List<BasicRecallItem> mergeByQueue(
            PriorityQueue<Pair<String, Pair<List<BasicRecallItem>, Integer>>> oriQueue) {
        PriorityQueue<Pair<String, Pair<List<BasicRecallItem>, Integer>>> itemQueue;
        if (mergeDimensionTopN > 0) {
            itemQueue = new PriorityQueue<>(oriQueue.size(), oriQueue.comparator());
            oriQueue.forEach(x -> {
                List<BasicRecallItem> itemList = x.getValue().getKey();
                if (mergeDimensionTopN < itemList.size()) {
                    itemQueue.add(Pair.of(x.getKey(),
                            Pair.of(itemList.subList(0, mergeDimensionTopN), x.getValue().getValue())));
                }
                else {
                    itemQueue.add(x);
                }
            });
        }
        else {
            itemQueue = oriQueue;
        }

        int totalCount = itemQueue.stream().mapToInt(x -> x.getValue().getKey().size()).sum();
        Map<String, Integer> dupMap = new LinkedHashMap<>(totalCount);
        List<BasicRecallItem> resultList = new ArrayList<>(totalCount);
        while (!itemQueue.isEmpty()) {
            if (StringUtils.isEmpty(mergeMode) || "index".equals(mergeMode)) {
                Pair<String, Pair<List<BasicRecallItem>, Integer>> ele = itemQueue.poll();
                if (ele != null) {
                    List<BasicRecallItem> tempList = ele.getValue().getKey();
                    for (BasicRecallItem tempItem : tempList) {
                        String uniqKey = getGlobalUniqueKey(tempItem);
                        addSelfMatchList(tempItem);
                        if (dupMap.containsKey(uniqKey)) {
                            BasicRecallItem savedItem = resultList.get(dupMap.get(uniqKey));
                            mergeBasicRecallItemInfo(savedItem, tempItem);
                        }
                        else {
                            resultList.add(tempItem);
                            dupMap.put(uniqKey, resultList.size() - 1);
                        }
                    }
                }
            }
            else if ("globalSort".equals(mergeMode)) {
                Pair<String, Pair<List<BasicRecallItem>, Integer>> ele = itemQueue.poll();
                if (ele != null) {
                    List<BasicRecallItem> recallItemList = ele.getValue().getKey();
                    for (BasicRecallItem item : recallItemList) {
                        addSelfMatchList(item);
                        String uniqueKey = getGlobalUniqueKey(item);
                        if (dupMap.containsKey(uniqueKey)) {
                            mergeBasicRecallItemInfo(resultList.get(dupMap.get(uniqueKey)), item);
                        }
                        else {
                            resultList.add(item);
                            dupMap.put(uniqueKey, resultList.size() - 1);
                        }
                        if (mergeTopN > 0 && dupMap.size() >= mergeTopN) {
                            break;
                        }
                    }
                }
            }
            else if ("snake".equals(mergeMode)) {
                Queue<Pair<String, Pair<List<BasicRecallItem>, Integer>>> fifoQueue = new CircularFifoQueue<>(
                        itemQueue.size());
                List<BasicRecallItem> tempList = new ArrayList<>(itemQueue.size() * 3);
                while (!itemQueue.isEmpty()) {
                    List<BasicRecallItem> lst = itemQueue.poll().getValue().getKey();
                    tempList.addAll(lst);
                }
                Map<String, List<BasicRecallItem>> result = tempList.stream()
                    .collect(Collectors.groupingBy(BasicRecallItem::matchName));
                List<String> recallMatchNameList = IntStream.range(0, vertex.getAnonymousDependencySize())
                    .mapToObj(this::getRecallMatchName)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
                for (String matchName : recallMatchNameList) {
                    List<BasicRecallItem> newItems = Opt16.ofNullable(result.get(matchName))
                        .orElse(Collections.emptyList());
                    sortItemListInplace(newItems);
                    Pair<String, Pair<List<BasicRecallItem>, Integer>> temp = Pair.of(matchName, Pair.of(newItems, 0));
                    fifoQueue.add(temp);
                }
                while (!fifoQueue.isEmpty()) {
                    Pair<String, Pair<List<BasicRecallItem>, Integer>> data = fifoQueue.poll();
                    List<BasicRecallItem> itemList = data.getValue().getKey();
                    int rowIdx = data.getValue().getValue();
                    int itemSize = itemList.size();
                    if (rowIdx < itemSize) {
                        BasicRecallItem item = itemList.get(rowIdx);
                        addSelfMatchList(item);
                        BasicRecallItem oldItem = null;
                        String itemKey = getGlobalUniqueKey(item);
                        if (dupMap.containsKey(itemKey)) {
                            oldItem = resultList.get(dupMap.get(itemKey));
                        }
                        else {
                            resultList.add(item);
                            dupMap.put(itemKey, resultList.size() - 1);
                        }
                        if (oldItem != null) {
                            mergeBasicRecallItemInfo(oldItem, item);
                        }
                        if (mergeTopN > 0 && dupMap.size() >= mergeTopN) {
                            break;
                        }
                        if (rowIdx + 1 < itemSize) {
                            fifoQueue.offer(Pair.of(data.getKey(), Pair.of(data.getValue().getKey(), rowIdx + 1)));
                        }
                    }
                }
            }
            else if ("mainpage_snake".equals(mergeMode)) {
                Queue<Pair<String, Pair<List<BasicRecallItem>, Integer>>> fifoQueue = new CircularFifoQueue<>(
                        itemQueue.size());
                while (!itemQueue.isEmpty()) {
                    fifoQueue.add(itemQueue.poll());
                }
                while (!fifoQueue.isEmpty()) {
                    Pair<String, Pair<List<BasicRecallItem>, Integer>> data = fifoQueue.poll();
                    List<BasicRecallItem> itemList = data.getValue().getKey();
                    int rowIdx = data.getValue().getValue();
                    int itemSize = itemList.size();
                    if (rowIdx < itemSize) {
                        BasicRecallItem item = itemList.get(rowIdx);
                        addSelfMatchList(item);
                        BasicRecallItem oldItem = null;
                        String itemKey = getGlobalUniqueKey(item);
                        if (dupMap.containsKey(itemKey)) {
                            oldItem = resultList.get(dupMap.get(itemKey));
                        }
                        else {
                            resultList.add(item);
                            dupMap.put(itemKey, resultList.size() - 1);
                        }
                        if (oldItem != null) {
                            mergeBasicRecallItemInfo(oldItem, item);
                        }
                        if (mergeTopN > 0 && dupMap.size() >= mergeTopN) {
                            break;
                        }
                        if (rowIdx + 1 < itemSize) {
                            fifoQueue.offer(Pair.of(data.getKey(), Pair.of(data.getValue().getKey(), rowIdx + 1)));
                        }
                    }
                }
            }
            if (mergeTopN > 0 && dupMap.size() >= mergeTopN) {
                break;
            }
        }
        return resultList;
    }

    protected String getGlobalUniqueKey(BasicRecallItem item) {
        return item.recallItemKey();
    }

    private void addSelfMatchList(BasicRecallItem item) {
        if (needMatchNameList || TraceUtils.isTraceDebug()) {
            if (item.matchNameList() == null) {
                item.matchNameList(new ArrayList<>());
                item.matchNameList().add(item.matchName());
            }
        }
        if (needKeyList || TraceUtils.isTraceDebug()) {
            if (item.keyList() == null) {
                item.keyList(new ArrayList<>());
                item.keyList().add(item.jimKey());
            }
        }
    }

    private void addSelfDistinctInfo(BasicRecallItem item, String key) {
        if (TraceUtils.isTraceDebug()) {
            ((List<String>) item.extData().computeIfAbsent("distinct_list", k -> new ArrayList<>())).add(key);
        }
    }

    private void addDistinctListInfo(BasicRecallItem savedValue, BasicRecallItem ignoredValue) {
        if (savedValue != null && ignoredValue != null && TraceUtils.isTraceDebug()) {
            List<String> savedDistinctList = (List<String>) savedValue.extData()
                .getOrDefault("distinct_list", new ArrayList<>());
            List<String> ignoredDistinctList = (List<String>) ignoredValue.extData()
                .getOrDefault("distinct_list", new ArrayList<>());
            if (CollectionUtils.isNotEmpty(ignoredDistinctList)) {
                savedDistinctList.addAll(ignoredDistinctList);
            }
            else {
                LogUtil.error("unexpected logic here");
            }
        }
    }

    private void mergeBasicRecallItemInfo(BasicRecallItem savedValue, BasicRecallItem ignoredValue) {
        if (savedValue != null && ignoredValue != null) {
            if (needMatchNameList || TraceUtils.isTraceDebug()) {
                if (savedValue.matchNameList() == null) {
                    savedValue.matchNameList(new ArrayList<>());
                }
                if (CollectionUtils.isNotEmpty(ignoredValue.matchNameList())) {
                    savedValue.matchNameList().addAll(ignoredValue.matchNameList());
                }
                else {
                    savedValue.matchNameList().add(ignoredValue.matchName());
                }
            }
            if (needKeyList || TraceUtils.isTraceDebug()) {
                if (savedValue.keyList() == null) {
                    savedValue.keyList(new ArrayList<>());
                }
                if (CollectionUtils.isNotEmpty(ignoredValue.keyList())) {
                    savedValue.keyList().addAll(ignoredValue.keyList());
                }
                else {
                    savedValue.keyList().add(ignoredValue.jimKey());
                }
            }
        }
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
