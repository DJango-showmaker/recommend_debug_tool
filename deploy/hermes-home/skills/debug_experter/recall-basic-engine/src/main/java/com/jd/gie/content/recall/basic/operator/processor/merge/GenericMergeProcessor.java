package com.jd.gie.content.recall.basic.operator.processor.merge;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.processor.inf.IMergeProcessor;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.*;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.strategy.impl.*;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.RequestUtils;
import com.jd.gie.content.recall.basic.operator.utils.RecallParamUtils;
import com.jd.gie.content.recall.basic.operator.utils.RecallMonitorUtils;
import com.jd.gie.content.recall.basic.operator.processor.merge.generic.exception.MissingFieldException;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.anyflow.GraphDependency;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;

import cn.hutool.core.util.NumberUtil;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;

/**
 * 通用融合处理器
 * <p>
 * 处理流程：去重 → 过滤 → 排序 → 配额
 * <p>
 * 配置方式： 1. 静态配置（JSON文件）：在afterInitProcessorConfig中加载mergerStrategyConfig 2.
 * 动态覆盖（请求参数）：在doMerge中从请求mergerStrategy覆盖
 *
 * @author recall-basic-engine
 */
@Slf4j
@Data
public class GenericMergeProcessor extends FlowProcessor implements IMergeProcessor {

    // 策略实例（每个类型可以有多个策略）
    private Map<StrategyType, List<MergerStrategy>> strategies = new EnumMap<>(StrategyType.class);

    // 常驻兜底策略，不被在线请求和配置覆盖（静态实例，避免重复创建）
    private static final List<MergerStrategy> FALLBACK_STRATEGIES;

    private Map<String, Object> originConfig;

    private CommonRecallConfig recallConfig;

    static {
        // 初始化兜底策略：recallItemKey去重 + matchScore降序排序
        FALLBACK_STRATEGIES = new ArrayList<>();
        FALLBACK_STRATEGIES.add(new CommonDeduplicationStrategy(Collections.emptyMap()));
        FALLBACK_STRATEGIES.add(new CommonSortStrategy(Collections.emptyMap()));
    }

    /**
     * 合并后保留的最大数量 (全局截断) -1 表示不限制
     */
    protected Integer mergeTopN;

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        return processorConfig;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        if (config instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> configMap = (Map<String, Object>) config;
            this.originConfig = configMap;

            // 解析全局 mergeTopN
            this.mergeTopN = NumberUtil
                .parseInt(String.valueOf(configMap.getOrDefault(ConstantsConfig.MERGE_TOP_N, "-1")));

            Object mergerStrategyConfigObj = configMap.get("mergerStrategyConfig");

            if (mergerStrategyConfigObj instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> mc = (Map<String, Object>) mergerStrategyConfigObj;
                try {
                    Map<StrategyType, List<MergerStrategy>> result = parseAllStrategies(mc);
                    this.strategies.putAll(result);
                    log.debug("GenericMergeProcessor initialized with config: {}", result.keySet());
                }
                catch (Exception e) {
                    log.error("GenericMergeProcessor static config parse error", e);
                }
                return true;
            }
        }

        log.debug("GenericMergeProcessor initialized without config, will use defaults");
        return true;
    }

    /**
     * 试解析所有策略（不直接修改实例状态）
     */
    private Map<StrategyType, List<MergerStrategy>> parseAllStrategies(Map<String, Object> config) {
        Map<StrategyType, List<MergerStrategy>> result = new EnumMap<>(StrategyType.class);
        String[] keys = { "deduplication", "filter", "sort", "quota" };
        StrategyType[] types = { StrategyType.DEDUPLICATION, StrategyType.FILTER, StrategyType.SORT,
                StrategyType.QUOTA };

        for (int i = 0; i < keys.length; i++) {
            if (config.containsKey(keys[i])) {
                List<MergerStrategy> list = parseStrategies(config.get(keys[i]), keys[i]);
                if (CollectionUtils.isNotEmpty(list)) {
                    result.put(types[i], list);
                }
            }
        }
        return result;
    }

    /**
     * 解析策略配置列表 支持两种格式：新格式：List<Map<Key, Config>> -> 根据Key实例化策略
     */
    @SuppressWarnings("unchecked")
    private List<MergerStrategy> parseStrategies(Object configObj, String type) {
        List<MergerStrategy> result = new ArrayList<>();
        if (configObj == null) {
            return result;
        }

        // 2. 新格式：List
        if (configObj instanceof List) {
            List<Object> list = (List<Object>) configObj;
            for (Object item : list) {
                if (item instanceof Map) {
                    Map<String, Object> itemMap = (Map<String, Object>) item;
                    // itemMap 应该是 { "StrategyClassName": { config... } }
                    // 取第一个Key作为类名
                    for (Map.Entry<String, Object> entry : itemMap.entrySet()) {
                        String className = entry.getKey();
                        Object strategyConfigObj = entry.getValue();
                        Map<String, Object> strategyConfig = Collections.emptyMap();
                        if (strategyConfigObj instanceof Map) {
                            strategyConfig = (Map<String, Object>) strategyConfigObj;
                        }

                        MergerStrategy strategy = createStrategy(className, strategyConfig);
                        if (strategy != null) {
                            result.add(strategy);
                        }
                        else {
                            // 找不到策略类或初始化失败，抛出异常以供校验拦截
                            throw new IllegalArgumentException("Unknown or invalid strategy: " + className);
                        }
                    }
                }
            }
        }
        return result;
    }

    /**
     * 根据名称创建策略实例
     */
    private MergerStrategy createStrategy(String name, Map<String, Object> config) {
        // 尝试映射标准策略名称
        switch (name) {
            case "CommonDeduplicationStrategy":
                return new CommonDeduplicationStrategy(config);
            case "CommonFilterStrategy":
                return new CommonFilterStrategy(config);
            case "ContextSetFilterStrategy":
                return new ContextSetFilterStrategy(config);
            case "CommonSortStrategy":
                return new CommonSortStrategy(config);
            case "CommonQuotaStrategy":
                return new CommonQuotaStrategy(config);
            case "DoublePrioritySortStrategy":
                return new DoublePrioritySortStrategy(config);
            default:
                // 此时不支持完全动态的反射加载，或者可以在这里扩展
                log.warn("Unknown strategy class name: {}", name);
                return null;
        }
    }

    @Override
    public int doProcess() {
        // 1. 初始化默认策略（如果未设置）
        initDefaultStrategies();

        // 2. 执行合并
        MaterialItems items = doMergeMultiRecall();
        return emitOutputData(items, 0, MaterialItems.class, items.getOutputCount());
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

    @Override
    public void beforeMergeResult(List<MaterialItems> recallLists) {
        if (!logBeforeMergeResult(this.originConfig)) {
            return;
        }
        PVLogInfoUtils.logAsync("beforeMerge", () -> {
            if (com.jd.ninen.graphengine.core.utils.CollectionUtils.isNotEmpty(recallLists)) {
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

    protected MaterialItems doMerge() {
        // 1. 聚合所有依赖的数据
        List<BasicRecallItem> allItems = aggregateItems();

        if (CollectionUtils.isEmpty(allItems)) {
            log.debug("No items to merge, returning empty result");
            return new MaterialItems(Collections.emptyList());
        }

        log.debug("Aggregated {} items from dependencies", allItems.size());
        // 2. 获取上下文并从请求中覆盖策略
        ProcessContext context = vertex.getGraphContext(ProcessContext.class);
        buildStrategiesFromReq(context);

        List<BasicRecallItem> result = allItems;

        try {
            // 3. 执行合并流程
            result = executeMerge(allItems, context);
        }
        catch (Exception e) {
            log.error("Merge execution failed, fallback to default strategies (dedup + sort)", e);
            reportFallback("merger_execution_error");

            // 使用兜底策略：recallItemKey去重 + matchScore降序排序
            try {
                result = executeDefaultFallback(allItems, context);
                log.info("Fallback execution succeeded, returned {} items", result.size());
            }
            catch (Exception fallbackError) {
                log.error("Fallback execution also failed, returning deduplicated original items", fallbackError);
                reportFallback("merger_fallback_error");

                // 最终兜底：返回简单去重的原始数据（按recallItemKey）
                Map<String, BasicRecallItem> dedupMap = new LinkedHashMap<>(allItems.size() * 2);
                for (BasicRecallItem item : allItems) {
                    if (item != null && item.recallItemKey() != null) {
                        dedupMap.putIfAbsent(item.recallItemKey(), item);
                    }
                }
                result = new ArrayList<>(dedupMap.values());
                log.warn("Final fallback: returned {} deduplicated items", result.size());
            }
        }

        // 4. 应用全局 mergeTopN (支持动态请求参数覆盖)
        int defaultLimit = this.mergeTopN != null ? this.mergeTopN : -1;
        int finalLimit = RecallParamUtils.getMergeTopN(context, defaultLimit);

        if (finalLimit > 0 && result.size() > finalLimit) {
            log.debug("Truncating result from {} to {}", result.size(), finalLimit);
            result = result.subList(0, finalLimit);
        }

        return convertToMaterialItems(result);
    }

    private List<BasicRecallItem> executeMerge(List<BasicRecallItem> input, ProcessContext context) {
        List<BasicRecallItem> result = input;
        for (StrategyType type : StrategyType.values()) {
            List<MergerStrategy> typeStrategies = strategies.get(type);

            if (CollectionUtils.isEmpty(typeStrategies)) {
                continue;
            }

            log.debug("Executing {} strategies for type: {}", typeStrategies.size(), type);
            int sizeBefore = result.size();

            // 依次执行该类型的所有策略
            for (MergerStrategy strategy : typeStrategies) {
                log.debug("  - Applying: {}", strategy.getClass().getSimpleName());
                result = strategy.execute(result, context);

                if (CollectionUtils.isEmpty(result)) {
                    log.warn("No items left after applying {}", strategy.getClass().getSimpleName());
                    break;
                }
            }

            if (CollectionUtils.isEmpty(result)) {
                break;
            }

            log.debug("After {}: {} -> {} items", type, sizeBefore, result.size());
        }
        return result;
    }

    /**
     * 使用兜底策略执行merge 兜底策略：recallItemKey去重 + matchScore降序排序
     */
    private List<BasicRecallItem> executeDefaultFallback(List<BasicRecallItem> input, ProcessContext context) {
        List<BasicRecallItem> result = input;

        for (MergerStrategy strategy : FALLBACK_STRATEGIES) {
            result = strategy.execute(result, context);
        }

        return result;
    }

    private void reportFallback(String errorKey) {
        MetricTag[] tags = { MetricTag.of("nodeId", ContextUtils.getNodeId()) };
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(RecallMonitorUtils.getEnvUmpKey(errorKey),
                ContextUtils.getGraphId(), tags);
        if (watcher != null) {
            MertricProvider.faultWatcher(watcher);
            watcher.closeWithElapsedTime(1, TimeUnit.MILLISECONDS);
        }
    }

    /**
     * 从请求上下文中覆盖策略配置
     * <p>
     * 约定key: "mergerStrategy" 格式同mergerStrategyConfig
     */
    @SuppressWarnings("unchecked")
    private void buildStrategiesFromReq(ProcessContext context) {
        if (context == null) {
            return;
        }

        // 从请求中获取策略覆盖配置
        Object mergerStrategyObj = RequestUtils.getProcessContextValue(context, "mergerStrategyConfig").orElse(null);
        if (!(mergerStrategyObj instanceof Map)) {
            log.debug("No mergerStrategy override in request");
            return;
        }

        Map<String, Object> reqMergerStrategy = (Map<String, Object>) mergerStrategyObj;
        log.debug("Request overrides mergerStrategy: {}", reqMergerStrategy.keySet());

        try {
            // 预校验请求配置
            Map<StrategyType, List<MergerStrategy>> newStrategies = parseAllStrategies(reqMergerStrategy);
            // 校验通过，执行覆盖。
            // 注意：这里为了保持原有设计采用 putAll，它会原子性地替换或增加对应类型的策略列表
            this.strategies.putAll(newStrategies);
        }
        catch (Exception e) {
            log.error("Invalid mergerStrategy in request, fallback to node config", e);
            reportConfigError();
        }
    }

    /**
     * 上报配置错误监控
     */
    private void reportConfigError() {
        String errorKey = "merger_strategy_config_error";
        MetricTag[] tags = { MetricTag.of("nodeId", ContextUtils.getNodeId()) };
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(RecallMonitorUtils.getEnvUmpKey(errorKey),
                ContextUtils.getGraphId(), tags);
        // 上报一次错误
        if (watcher != null) {
            MertricProvider.faultWatcher(watcher);
            watcher.closeWithElapsedTime(1, TimeUnit.MILLISECONDS);
        }
    }

    /**
     * 聚合所有依赖的召回数据
     */
    protected List<BasicRecallItem> aggregateItems() {
        List<BasicRecallItem> allItems = new ArrayList<>();

        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            GraphDependency dependency = vertex.getAnonymousDependency(i);
            MaterialItems items = dependency.getTarget().getValue(MaterialItems.class);

            if (items != null && items.data() != null) {
                for (SimpleDoc doc : items.data()) {
                    BasicRecallItem item = doc.getFieldValue(brBasicRecallItem);
                    if (item != null) {
                        allItems.add(item);
                    }
                }
            }
        }

        return allItems;
    }

    /**
     * 将BasicRecallItem列表转换为MaterialItems
     */
    protected MaterialItems convertToMaterialItems(List<BasicRecallItem> items) {
        return MaterialItems.fromBasicRecallItems(items);
    }

    /**
     * 初始化默认策略（如果未配置）
     */
    protected void initDefaultStrategies() {
        if (strategies.isEmpty()) {
            // 默认添加去重和排序
            addStrategy(new CommonDeduplicationStrategy(Collections.emptyMap()));
            addStrategy(new CommonSortStrategy(Collections.emptyMap()));
            log.debug("Initialized default strategies: deduplication + sort");
        }
    }

    /**
     * 添加策略实例
     */
    public void addStrategy(MergerStrategy strategy) {
        StrategyType type = strategy.getType();
        strategies.computeIfAbsent(type, k -> new ArrayList<>()).add(strategy);
    }

    /**
     * 批量设置某个类型的策略列表
     * @param type 策略类型
     * @param strategyList 策略列表
     */
    public void setStrategies(StrategyType type, List<MergerStrategy> strategyList) {
        if (strategyList != null && !strategyList.isEmpty()) {
            strategies.put(type, new ArrayList<>(strategyList));
            log.debug("Set {} custom strategies for type: {}", strategyList.size(), type);
        }
    }

    @Override
    public boolean dataSetUp() {
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            vertex.getAnonymousDependency(i).getTarget().declareType(MaterialItems.class);
        }
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.MERGE;
    }

}
