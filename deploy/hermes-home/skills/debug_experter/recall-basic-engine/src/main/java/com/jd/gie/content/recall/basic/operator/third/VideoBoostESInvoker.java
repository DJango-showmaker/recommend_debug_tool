package com.jd.gie.content.recall.basic.operator.third;

import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.gie.content.recall.basic.model.ESRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.jsf.gd.util.StringUtils;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.search.builder.SearchSourceBuilder;

import java.util.*;
import java.util.stream.Collectors;

@Data
@Slf4j
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
public class VideoBoostESInvoker extends CachedESInvoker {

    private static final String cacheHitUmpKey = "recall.basic.video.boost.cache.hit";

    private static final String cacheRequestHitUmpKey = "recall.basic.video.boost.cache.hit";

    private static final String cacheSizeUmpKey = "recall.basic.video.boost.cache.size";

    public VideoBoostESInvoker(String esSource) {
        super(esSource);
    }

    @Override
    public Opt16<List<ESRecallItem>> doInvoke() {
        if (Boolean.TRUE.equals(invokeParam.getRecallConfig().getIsTriggerRequired())
                && CollectionUtils.isEmpty(invokeParam.getTriggerItems())) {
            return Opt16.empty();
        }
        return super.doInvoke();
    }

    protected SearchRequest createSearchRequest() {
        if (StringUtils.isEmpty(invokeParam.getIndexName())) {
            throw new RuntimeException(this.getClass().getSimpleName() + " lack indexName");
        }

        SearchSourceBuilder sourceBuilder = new SearchSourceBuilder();

        // 使用requestSourceFields，如果为空则从sourceIncludes初始化
        List<String> requestSourceFields = invokeParam.getRequestSourceFields();
        if (requestSourceFields == null) {
            requestSourceFields = invokeParam.getSourceIncludes() != null
                    ? new ArrayList<>(invokeParam.getSourceIncludes()) : new ArrayList<>();
        }
        if (StringUtils.isNotBlank(invokeParam.getRecallConfig().getTriggerParamName())) {
            requestSourceFields.add(invokeParam.getRecallConfig().getTriggerParamName());
        }
        invokeParam.setRequestSourceFields(requestSourceFields);
        if (invokeParam.isNeedSource()) {
            sourceBuilder.fetchSource(requestSourceFields.stream().distinct().toArray(String[]::new), new String[] {});
        }
        if (CollectionUtils.isNotEmpty(invokeParam.getStoredFields())) {
            sourceBuilder.storedFields(invokeParam.getStoredFields());
        }

        BoolQueryBuilder topBoolQuery = QueryBuilders.boolQuery();
        BoolQueryBuilder boolQuery = buildQuery(invokeParam);
        buildFunctionScoreQuery(topBoolQuery, boolQuery, invokeParam);

        // 创建 filter bool 查询，将 trigger 和 script 查询放在最前面
        BoolQueryBuilder filterBoolQuery = QueryBuilders.boolQuery();
        buildTriggerFilters(filterBoolQuery, invokeParam);
        buildScriptQuery(filterBoolQuery, invokeParam);
        if (filterBoolQuery.hasClauses()) {
            topBoolQuery.filter(filterBoolQuery);
        }

        buildFilters(topBoolQuery, invokeParam);
        buildRangeFilters(topBoolQuery, invokeParam);
        buildNestedRangeFilters(topBoolQuery, invokeParam);

        sourceBuilder.query(topBoolQuery);
        buildDistinctQuery(sourceBuilder, invokeParam);
        buildFetchFields(sourceBuilder, invokeParam);
        buildTimeOut(sourceBuilder, invokeParam);
        buildSort(sourceBuilder, invokeParam);

        int returnCount = invokeParam.getReturnCount();
        returnCount = returnCount <= 0 ? 1000 : returnCount;
        sourceBuilder.size(returnCount);
        LogUtil.debug("{} {} search request={}", ContextUtils.getNodeId(), this.getClass().getSimpleName(),
                sourceBuilder);
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog(sourceBuilder.toString());
        }
        return new SearchRequest(invokeParam.getIndexName()).source(sourceBuilder);
    }

    @Override
    protected String getCacheHitUmpKey() {
        return cacheHitUmpKey;
    }

    @Override
    protected String getCacheSizeUmpKey() {
        return cacheSizeUmpKey;
    }

    @Override
    protected String getCacheRequestHitUmpKey() {
        return cacheRequestHitUmpKey;
    }

    /**
     * 构建触发器过滤条件。
     * <p>
     * 根据配置的触发器参数名称和触发项列表，构建ES查询的过滤条件。 对于tag_list类型的参数，会进行特殊处理：统计每个triggerKey的出现频次，
     * 按照频次降序排序（频次相同时按首次出现位置升序排序），然后取前N个作为过滤条件。
     * 对于其他类型的参数，直接提取所有非空的triggerKey并去重，取前N个作为过滤条件。
     * </p>
     * @param topQuery 顶层布尔查询构建器，用于添加过滤条件
     * @param invokeParam ES调用参数，包含回调配置和触发项信息
     */
    protected void buildTriggerFilters(BoolQueryBuilder topQuery, ESInvokeParam invokeParam) {
        ESRecallConfig recallConfig = invokeParam.getRecallConfig();
        List<TriggerItem> triggerItems = invokeParam.getTriggerItems();
        String triggerParamName = recallConfig.getTriggerParamName();
        int triggerCount = (recallConfig.getTriggerCount() != null && recallConfig.getTriggerCount() > 0)
                ? recallConfig.getTriggerCount() : 1000;

        if (StringUtils.isEmpty(triggerParamName) || CollectionUtils.isEmpty(triggerItems)) {
            return;
        }

        List<String> triggerKeys = extractTriggerKeys(triggerItems, triggerParamName, triggerCount);
        if (CollectionUtils.isEmpty(triggerKeys)) {
            return;
        }

        topQuery.filter(QueryBuilders.termsQuery(triggerParamName, triggerKeys));
        LogUtil.debug("{} add trigger filter: {} in {}", this.getClass().getSimpleName(), triggerParamName,
                triggerKeys);
    }

    /**
     * 从触发项列表中提取触发器键值列表。
     * <p>
     * 当triggerParamName包含"tag"时，会统计每个triggerKey的出现频次和首次出现位置， 按照频次降序、首次出现位置升序排序后取前N个。
     * 其他情况下，直接提取所有非空的triggerKey并去重，取前N个。
     * </p>
     * @param triggerItems 触发项列表
     * @param triggerParamName 触发器参数名称
     * @param triggerCount 需要提取的触发器数量上限
     * @return 提取的触发器键值列表
     */
    private List<String> extractTriggerKeys(List<TriggerItem> triggerItems, String triggerParamName, int triggerCount) {
        if (StringUtils.isNotBlank(triggerParamName) && triggerParamName.contains("tag")) {
            return extractTagListKeys(triggerItems, triggerCount);
        }
        else {
            return extractCommonKeys(triggerItems, triggerCount);
        }
    }

    /**
     * 提取tag_list类型的触发器键值。 1. 对于相同jimKey(vid)的triggerKey，只保留前5个参与筛选 2.
     * 统计每个triggerKey的出现频次和首次出现位置 3. 按频次降序、首次出现位置升序排序后取前N个
     * @param triggerItems trigger列表
     * @param triggerCount 需要提取的数量上限
     * @return 排序后的trigger键值列表
     */
    private List<String> extractTagListKeys(List<TriggerItem> triggerItems, int triggerCount) {
        // 第一步：按jimKey分组，记录每组已保留的triggerKey数量
        Map<String, Integer> jimKeyCountMap = new HashMap<>();

        // 第二步：筛选有效的triggerKey索引（jimKey限制 + triggerKey非空）
        List<Integer> validIndexes = new ArrayList<>();

        for (int i = 0; i < triggerItems.size(); i++) {
            TriggerItem item = triggerItems.get(i);
            if (StringUtils.isEmpty(item.triggerKey())) {
                continue;
            }
            String jimKey = item.jimKey();
            int currentCount = jimKeyCountMap.getOrDefault(jimKey, 0);
            // 每个jimKey只保留前5个triggerKey
            if (currentCount < 5) {
                validIndexes.add(i);
                jimKeyCountMap.put(jimKey, currentCount + 1);
            }
        }

        // 第三步：基于有效索引统计频次和首次出现位置
        Map<String, Long> frequencyMap = new HashMap<>();
        Map<String, Integer> firstIndexMap = new HashMap<>();

        for (Integer index : validIndexes) {
            String triggerKey = triggerItems.get(index).triggerKey();
            // 统计频次
            frequencyMap.merge(triggerKey, 1L, Long::sum);
            // 记录首次出现位置（基于原始索引）
            firstIndexMap.putIfAbsent(triggerKey, index);
        }

        // 第四步：按频次降序、首次出现位置升序排序，取前N个
        return frequencyMap.keySet()
            .stream()
            .sorted(Comparator.<String>comparingLong(frequencyMap::get).reversed().thenComparing(firstIndexMap::get))
            .limit(triggerCount)
            .collect(Collectors.toList());
    }

    /**
     * 提取普通类型的触发器键值。 直接提取所有非空的triggerKey并去重，取前N个。
     * @param triggerItems 触发项列表
     * @param triggerCount 需要提取的数量上限
     * @return 去重后的触发器键值列表
     */
    private List<String> extractCommonKeys(List<TriggerItem> triggerItems, int triggerCount) {
        return triggerItems.stream()
            .map(TriggerItem::triggerKey)
            .filter(StringUtils::isNotEmpty)
            .distinct()
            .limit(triggerCount)
            .collect(Collectors.toList());
    }

}
