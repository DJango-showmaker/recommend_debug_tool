package com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl;

import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.MergerStrategy;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.StrategyType;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.util.MergeStrategyErrorReporter;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;

import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;

import java.util.*;

/**
 * 通用去重策略 输入：包含重复项的列表 输出：去重后的列表
 * <p>
 * 支持两种配置方式（优先级从高到低）： 1. 字段列表 (dedupKeys) - 从 Config 中获取 2. 默认使用 recallItemKey
 * <p>
 * 支持两种去重排序配置： 1. 默认按 matchScore 降序 2. sortConfig.sortFields 多维排序覆盖默认行为
 *
 * @author recall-basic-engine
 */
public class CommonDeduplicationStrategy implements MergerStrategy {

    private static final String DEDUP_KEYS_PARAM = "dedupKeys";

    private final List<String> dedupFields;

    private final boolean needMatchNameList;

    private final boolean needKeyList;

    private final Comparator<BasicRecallItem> itemComparator;

    public CommonDeduplicationStrategy(Map<String, Object> config) {
        this.dedupFields = parseDedupFields(config);
        this.needMatchNameList = MapUtils.getBooleanValue(config, "needMatchNameList", false);
        this.needKeyList = MapUtils.getBooleanValue(config, "needKeyList", false);
        this.itemComparator = RecallItemSortComparatorBuilder
            .build(RecallItemSortComparatorBuilder.normalizeDedupSortConfig(config));
    }

    @Override
    public List<BasicRecallItem> execute(List<BasicRecallItem> items, ProcessContext context) {
        if (CollectionUtils.isEmpty(items)) {
            return items;
        }

        items.sort(itemComparator);

        List<BasicRecallItem> result = new ArrayList<>(items.size());
        // 使用Map来存储已存在的Item，key为去重键，value为已保留的Item对象
        // 这样当发现重复时，可以获取到已保留的对象进行信息合并
        Map<String, BasicRecallItem> seenItems = new HashMap<>(items.size() * 2);

        // 字段存在性统计
        Map<String, Integer> fieldExistsCount = new HashMap<>();
        Map<String, Integer> fieldMissingCount = new HashMap<>();
        for (String field : dedupFields) {
            fieldExistsCount.put(field, 0);
            fieldMissingCount.put(field, 0);
        }

        for (BasicRecallItem item : items) {
            if (item == null) {
                continue;
            }

            // 统计字段存在情况
            for (String field : dedupFields) {
                BasicRecallItem.FieldResult fieldResult = item.getFieldValueStrict(field);
                if (fieldResult.exists()) {
                    fieldExistsCount.put(field, fieldExistsCount.get(field) + 1);
                }
                else {
                    fieldMissingCount.put(field, fieldMissingCount.get(field) + 1);
                }
            }

            String key = generateDedupKey(item);
            if (key == null) {
                addSelfMatchList(item);
                result.add(item);
                continue;
            }

            if (seenItems.containsKey(key)) {
                // 如果key已存在,说明是重复项
                // 获取已保留的Item (savedValue) 和 当前被丢弃的Item (ignoredValue)
                BasicRecallItem savedValue = seenItems.get(key);
                mergeBasicRecallItemInfo(savedValue, item);
            }
            else {
                // 如果key不存在,加入结果集并记录
                // 首次添加时,先将自己加入到matchList中
                addSelfMatchList(item);
                seenItems.put(key, item);
                result.add(item);
            }
        }

        // 上报字段统计信息
        for (String field : dedupFields) {
            int exists = fieldExistsCount.getOrDefault(field, 0);
            int missing = fieldMissingCount.getOrDefault(field, 0);
            MergeStrategyErrorReporter.reportFieldStatistics("dedup", field, exists, missing);
        }

        return result;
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
    public StrategyType getType() {
        return StrategyType.DEDUPLICATION;
    }

    /**
     * 生成去重键 优先级：字段列表 > 默认recallItemKey
     */
    private String generateDedupKey(BasicRecallItem item) {
        if (CollectionUtils.isEmpty(dedupFields)) {
            String key = item.recallItemKey();
            return key != null ? key : "null";
        }

        if (dedupFields.size() == 1) {
            String field = dedupFields.get(0);
            BasicRecallItem.FieldResult result = item.getFieldValueStrict(field);
            if (!result.exists() || result.value() == null) {
                return null;
            }
            return result.value().toString();
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < dedupFields.size(); i++) {
            if (i > 0) {
                sb.append('_');
            }
            String field = dedupFields.get(i);
            BasicRecallItem.FieldResult result = item.getFieldValueStrict(field);
            if (!result.exists() || result.value() == null) {
                return null;
            }
            sb.append(result.value().toString());
        }
        return sb.toString();
    }

    private List<String> parseDedupFields(Map<String, Object> config) {
        if (MapUtils.isEmpty(config)) {
            return Collections.emptyList();
        }
        Object val = config.get(DEDUP_KEYS_PARAM);
        if (val instanceof List) {
            @SuppressWarnings("unchecked")
            List<String> list = (List<String>) val;
            return list;
        }
        return Collections.emptyList();
    }

}
