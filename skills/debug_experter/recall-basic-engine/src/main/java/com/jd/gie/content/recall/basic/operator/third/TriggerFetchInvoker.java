package com.jd.gie.content.recall.basic.operator.third;

import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.MonitorUtils;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.gie.framework.common.util.Opt16;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.*;

@Slf4j
public class TriggerFetchInvoker extends CommonJimDBInvoker {

    private boolean needSort;

    public TriggerFetchInvoker() {
    }

    public TriggerFetchInvoker(String jimDbSource, BasicRecallInvokeParam basicInvokeParam) {
        super(jimDbSource, basicInvokeParam);
        needSort = basicInvokeParam.triggerCount() > 0 && "rank".equals(basicInvokeParam.triggerSortStrategy());
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("parse use rank:%s", needSort);
        }
    }

    @Override
    @NotNull
    protected Map<String, MatchDocs<SimpleDoc>> getStrTypedSourceMatchDocs(String[] keys) {
        List<String> values = getStrValues(keys);
        if (values == null) {
            LogUtil.debug("{} values empty!", this.getClass().getSimpleName());
            return Maps.newHashMap();
        }
        Map<String, List<TriggerItem>> itemListMap = new HashMap<>(values.size());
        int totalCount = 0;
        int dupCount = 0;
        int expectedRowCount = 0;
        for (int i = 0; i < keys.length; i++) {
            String str = values.get(i);
            if (Objects.nonNull(str)) {
                String poolIdKey = Opt16.ofNullable(basicInvokeParam.poolIdKey()).orElse(ConstantsConfig.POOL_ID);
                MatchDocs<SimpleDoc> temp = parseOneJimValue(str, type, keys[i], mergeSource(keys[i], i), null,
                        expectedRowCount);
                expectedRowCount = temp.size();
                int tempIdx = i;
                List<TriggerItem> items = temp.getData()
                    .stream()
                    .map(x -> convertTriggerItem(x, keys[tempIdx], poolIdKey, mergeSource(keys[tempIdx], tempIdx)))
                    .collect(Collectors.toList());
                Set<String> dupKeySet = new HashSet<>();
                List<TriggerItem> newItems = items.stream()
                    .filter(x -> dupKeySet.add(x.triggerKey()))
                    .collect(Collectors.toList());
                dupCount += items.size() - newItems.size();
                totalCount += newItems.size();
                itemListMap.put(keys[i], newItems);
                if ((!needSort) && basicInvokeParam.triggerCount() > 0
                        && totalCount > basicInvokeParam.triggerCount()) {
                    break;
                }
            }
        }
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("recall result itemKey dup phase 1 count:%s", dupCount);
        }
        MonitorUtils.reportCommonCountMonitor(dupCount, dupJimResultCountPhaseFirstUmpKey);
        return itemListMap.entrySet()
            .stream()
            .collect(Collectors.toMap(Map.Entry::getKey, o -> MatchDocs.toMatchDocs(o.getValue().stream().map(t -> {
                SimpleDoc r = new SimpleDoc();
                r.setFieldValue(brTriggerItem, t);
                return r;
            }).collect(Collectors.toList()))));
    }

    @Override
    protected Opt16<MatchDocs<SimpleDoc>> responseProcess(Opt16<MatchDocs<SimpleDoc>> optData) {
        if (!optData.isPresent()) {
            return optData;
        }
        List<SimpleDoc> itemList = optData.get().getData();
        List<TriggerItem> dupedList = dupJimDBItems(itemList, brTriggerItem);
        MonitorUtils.reportCommonCountMonitor(dupedList.size(), responseCountBeforeTruncateUmpKey);
        if (basicInvokeParam.triggerCount() > 0 && itemList.size() > basicInvokeParam.triggerCount()) {
            if (needSort) {
                if ("asc".equals(basicInvokeParam.recallConfig().getSortDirection())) {
                    dupedList.sort(Comparator.comparingDouble(TriggerItem::triggerScore));
                }
                else if ("desc".equals(basicInvokeParam.recallConfig().getSortDirection())) {
                    dupedList.sort(Comparator.<TriggerItem>comparingDouble(TriggerItem::triggerScore).reversed());
                }
                else {
                    dupedList.sort(Comparator.<TriggerItem>comparingDouble(TriggerItem::triggerScore).reversed());
                }
            }
            dupedList = dupedList.subList(0, basicInvokeParam.triggerCount());
        }
        List<SimpleDoc> newItems = dupedList.stream().map(this::convertItemToLocalDoc).collect(Collectors.toList());
        return Opt16.ofNullable(MatchDocs.toMatchDocs(newItems));
    }

    protected TriggerItem convertTriggerItem(SimpleDoc doc, String jimKey, String poolIdKey,
            Map<String, Object> sourceValue) {
        return new TriggerItem().jimKey(jimKey)
            .triggerKey(doc.getId())
            .type(type)
            .poolId((String) Opt16.ofNullable(sourceValue).map(x -> x.get(poolIdKey)).orElse(null))
            .triggerScore(doc.getFieldValue(brTriggerScore))
            .timeStamp(Opt16.ofNullable(doc.<Long>getFieldValue(brTriggerTS)).orElse(0L))
            .source(sourceValue)
            .triggerType(basicInvokeParam.triggerType());
    }

}
