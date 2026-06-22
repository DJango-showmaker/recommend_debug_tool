package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.util.NumberUtil;
import com.alibaba.fastjson2.JSON;
import com.github.benmanes.caffeine.cache.Cache;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.data.CommonESCacheConfig;
import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.gie.content.recall.basic.model.data.ESSortParam;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.*;
import com.jd.gie.content.recall.basic.operator.third.es.ESFilterItem;
import com.jd.gie.content.recall.basic.model.ESRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.framework.common.cache.CacheManager;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.enums.Type;
import com.jd.gie.framework.common.util.MvelHelper;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.io.Serializable;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

import com.jd.jsf.gd.util.StringUtils;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;

@Slf4j
@Data
public class CommonESRecallProcessor extends FlowProcessor {

    private ESRecallConfig recallConfig = new ESRecallConfig();

    private Serializable scoreCompiledExpr;

    protected String triggerParam;

    private Set<String> triggerKeys;

    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        if (vertex.getAnonymousDependencySize() > 1) {
            vertex.getAnonymousDependency(1).getTarget().declareType(MaterialItems.class);
        }
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig commonRecallConfig) {
        super.doInitProcessorConfig(processorConfig, commonRecallConfig);
        // ========== 基本类型字段（非引用类型） ==========
        getRecallConfig().setDataSource((String) processorConfig.get(ConstantsConfig.DATA_SOURCE));
        getRecallConfig().setIndexName((String) processorConfig.get(ConstantsConfig.ES_INDEX_NAME));
        getRecallConfig().setPkField((String) processorConfig.get(ConstantsConfig.ES_PK_FIELD));
        getRecallConfig().setActivityType((String) processorConfig.get(ConstantsConfig.ES_ACTIVITY_TYPE));
        getRecallConfig()
            .setSubSkuSortStrategy((String) processorConfig.get(ConstantsConfig.ES_ACTIVITY_SKU_SORT_STRATEGY));
        getRecallConfig().setDistinctKey((String) processorConfig.get(ConstantsConfig.ES_DISTINCT_KEY));
        getRecallConfig().setEsQueryScript((String) processorConfig.get(ConstantsConfig.ES_QUERY_SCRIPT));
        getRecallConfig().setSearchQueryParam((String) processorConfig.get(ConstantsConfig.ES_SEARCH_QUERY_PARAM));
        getRecallConfig().setTriggerParam((String) processorConfig.get(ConstantsConfig.TRIGGER_PARAM));
        getRecallConfig().setTriggerParamName((String) processorConfig.get(ConstantsConfig.TRIGGER_PARAM_NAME));
        getRecallConfig().setIsTriggerRequired((Boolean) processorConfig.get(ConstantsConfig.IS_TRIGGER_REQUIRED));
        getRecallConfig().setTriggerCount(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TRIGGER_COUNT, "-1"))));
        getRecallConfig()
            .setTriggerCountParamName(Opt16.ofNullable(processorConfig.get(ConstantsConfig.TRIGGER_COUNT_PARAM_NAME))
                .map(Object::toString)
                .orElse(null));
        getRecallConfig().setTriggerSortStrategy(
                (String) processorConfig.getOrDefault(ConstantsConfig.TRIGGER_SORT_STRATEGY, "index"));
        getRecallConfig().setTriggerType(TriggerType.getValue(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TRIGGER_TYPE, "0")))));
        getRecallConfig().setType(Type
            .getValue(NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TYPE, "0")))));
        getRecallConfig().setTimeout(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TIMEOUT, "0"))));
        getRecallConfig().setTriggerCountPerKey(NumberUtil
            .parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TRIGGER_COUNT_PER_KEY, "-1"))));
        getRecallConfig().setRecallSortStrategy((String) processorConfig.get(ConstantsConfig.RECALL_SORT_STRATEGY));
        getRecallConfig().setMatchCount(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.MATCH_COUNT, "-1"))));
        getRecallConfig()
            .setMatchCountParamName(Opt16.ofNullable(processorConfig.get(ConstantsConfig.MATCH_COUNT_PARAM_NAME))
                .map(Object::toString)
                .orElse(null));
        getRecallConfig().setMatchPriority(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.MATCH_PRIORITY, "0"))));
        getRecallConfig().setMatchName((String) processorConfig.getOrDefault(ConstantsConfig.MATCH_NAME, ""));
        getRecallConfig()
            .setRecallFilterByContent((Boolean) processorConfig.getOrDefault(ConstantsConfig.FILTER_DIM_CONTENT, true));
        getRecallConfig()
            .setRecallFilterByAuthor((Boolean) processorConfig.getOrDefault(ConstantsConfig.FILTER_DIM_AUTHOR, false));
        getRecallConfig()
            .setRecallFilterBySku((Boolean) processorConfig.getOrDefault(ConstantsConfig.FILTER_DIM_SKU, true));
        getRecallConfig().setTransScoreExpression(
                (String) processorConfig.getOrDefault(ConstantsConfig.TRANS_SCORE_EXPRESSION, null));
        getRecallConfig()
            .setSkuFieldName((String) processorConfig.getOrDefault(ConstantsConfig.ES_SKU_FIELD_NAME, null));

        // ========== 引用类型字段（List/Map）- 创建不可变类型防止并发修改 ==========
        // List<String> 类型字段
        getRecallConfig().setSourceIncludes(
                createImmutableList((List<String>) processorConfig.get(ConstantsConfig.ES_SOURCE_INCLUDES)));
        getRecallConfig()
            .setStoredFields(createImmutableList((List<String>) processorConfig.get(ConstantsConfig.ES_STORE_FIELDS)));
        getRecallConfig()
            .setMultiValues(createImmutableList((List<String>) processorConfig.get(ConstantsConfig.ES_MULTI_VALUES)));
        getRecallConfig()
            .setSearchFields(createImmutableList((List<String>) processorConfig.get(ConstantsConfig.ES_SEARCH_FIELDS)));
        getRecallConfig().setSearchQueryParam((String) processorConfig.get(ConstantsConfig.ES_SEARCH_QUERY_PARAM));
        getRecallConfig().setMatchNameFields(
                createImmutableList((List<String>) processorConfig.get(ConstantsConfig.MATCH_NAME_FIELDS)));
        getRecallConfig().setFilterContextData(
                "true".equals(processorConfig.getOrDefault(ConstantsConfig.FILTER_CONTEXT_DATA, "true")));

        // Map<String, String> 类型字段
        getRecallConfig().setFieldMapping(
                createImmutableMap((Map<String, String>) processorConfig.get(ConstantsConfig.ES_FIELD_MAPPING)));
        getRecallConfig().setRequestFilterConfig(
                createImmutableMap((Map<String, String>) processorConfig.get(ConstantsConfig.ES_REQUEST_FILTER)));
        getRecallConfig().setDataSourceMapping(
                createImmutableMap((Map<String, String>) processorConfig.get(ConstantsConfig.INDEX_NAME_MAPPING)));

        // Map<String, Object> 类型字段
        getRecallConfig().setDefaultFilterConfig(
                createImmutableObjectMap((Map<String, Object>) processorConfig.get(ConstantsConfig.ES_DEFAULT_FILTER)));
        getRecallConfig().setRangeFilterConfig(
                createImmutableObjectMap((Map<String, Object>) processorConfig.get(ConstantsConfig.ES_RANGE_FILTER)));
        getRecallConfig().setNestedRangeFilterConfig(createImmutableObjectMap(
                (Map<String, Object>) processorConfig.get(ConstantsConfig.ES_NESTED_RANGE_FILTER)));
        getRecallConfig().setRecallFilterExtFields(createImmutableMap(
                (Map<String, String>) processorConfig.getOrDefault(ConstantsConfig.FILTER_DIM_EXT_FIELDS, null)));
        getRecallConfig().setRowConfig(createImmutableObjectMap(
                (Map<String, Object>) processorConfig.getOrDefault(ConstantsConfig.ROW_CONFIG, null)));

        // Map<String, Map<String, String>> 类型字段
        getRecallConfig().setFieldConfig(createImmutableNestedMap(
                (Map<String, Map<String, String>>) processorConfig.get(ConstantsConfig.ES_FIELD_CONFIG)));

        // ========== 复杂对象类型字段 ==========
        // ESFilterItem 列表
        Object esRequestFilterItemsObj = processorConfig.get(ConstantsConfig.ES_REQUEST_FILTER_ITEMS);
        if (esRequestFilterItemsObj instanceof List<?>) {
            List<?> esRequestFilterItemsList = (List<?>) esRequestFilterItemsObj;
            if (!esRequestFilterItemsList.isEmpty()) {
                List<ESFilterItem> requestFilterItems = esRequestFilterItemsList.stream()
                    .map(item -> ObjectMapperUtils.mapper.convertValue(item, ESFilterItem.class))
                    .collect(Collectors.toList());
                getRecallConfig().setRequestFilterItems(new ArrayList<>((requestFilterItems)));
            }
        }

        // FunctionScoreConfig
        Object esFuncScoreConfigObj = processorConfig.get(ConstantsConfig.ES_FUNC_SCORE_CONFIG);
        if (esFuncScoreConfigObj instanceof Map<?, ?>) {
            Map<String, Object> esFuncScoreConfigMap = (Map<String, Object>) esFuncScoreConfigObj;
            if (!esFuncScoreConfigMap.isEmpty()) {
                ESInvokeParam.FunctionScoreConfig functionScoreConfig = ObjectMapperUtils.mapper
                    .convertValue(esFuncScoreConfigMap, ESInvokeParam.FunctionScoreConfig.class);
                getRecallConfig().setFunctionScoreConfig(functionScoreConfig);
            }
        }

        // ESSortParam 列表
        Object esSortConfigObj = processorConfig.get(ConstantsConfig.ES_SORT_CONFIG);
        if (esSortConfigObj instanceof List<?>) {
            List<?> esSortConfigList = (List<?>) esSortConfigObj;
            if (!esSortConfigList.isEmpty()) {
                List<ESSortParam> sortParams = esSortConfigList.stream()
                    .map(item -> ObjectMapperUtils.mapper.convertValue(item, ESSortParam.class))
                    .collect(Collectors.toList());
                getRecallConfig().setSortConfig(Collections.unmodifiableList(sortParams));
            }
        }

        // Cache 配置
        Object cacheConfigValue = processorConfig.get(ConstantsConfig.CACHE);
        boolean cache = Boolean.TRUE.equals(cacheConfigValue)
                || "true".equalsIgnoreCase(String.valueOf(cacheConfigValue));
        getRecallConfig().setCache(cache);
        if (cache) {
            Object cacheConfig = processorConfig.getOrDefault("cacheConfig", null);
            if (cacheConfig != null) {
                getRecallConfig()
                    .setCacheConfig(JSON.parseObject(cacheConfig.toString(), CacheManager.CacheConfig.class));
            }
            else {
                CacheManager.CacheConfig config = new CacheManager.CacheConfig();
                config.setCacheName(vertex.getName());
                getRecallConfig().setCacheConfig(config);
            }
        }

        // CommonESCacheConfig
        Object esCommonCacheConfig = processorConfig.get(ConstantsConfig.ES_COMMON_CACHE_CONFIG);
        if (esCommonCacheConfig instanceof Map<?, ?>) {
            CommonESCacheConfig tempConfig = ObjectMapperUtils.mapper.convertValue(esCommonCacheConfig,
                    CommonESCacheConfig.class);
            getRecallConfig().setCommonCacheConfig(tempConfig);
        }

        return recallConfig;
    }

    /**
     * 创建不可变的 List<String>，防止并发修改
     */
    private List<String> createImmutableList(List<String> source) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(source);
    }

    /**
     * 创建不可变的 Map<String, String>，防止并发修改
     */
    private Map<String, String> createImmutableMap(Map<String, String> source) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyMap();
        }
        return Collections.unmodifiableMap(source);
    }

    /**
     * 创建不可变的 Map<String, Object>，防止并发修改
     */
    private Map<String, Object> createImmutableObjectMap(Map<String, ?> source) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyMap();
        }
        return Collections.unmodifiableMap(source);
    }

    /**
     * 创建不可变的嵌套 Map<String, Map<String, String>>，防止并发修改
     */
    private Map<String, Map<String, String>> createImmutableNestedMap(Map<String, Map<String, String>> source) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyMap();
        }
        return Collections.unmodifiableMap(source);
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        if (!super.afterInitProcessorConfig(config)) {
            LogUtil.error("afterInitProcessorConfig failed, {}", vertex.getName());
            return false;
        }
        recallConfig = (ESRecallConfig) config;
        try {
            if (recallConfig.getTransScoreExpression() != null) {
                Cache<String, Serializable> cache = CacheManager.getInstance()
                    .getCache(recallConfig.getKeyPatternCacheConfig());
                if (null == cache) {
                    scoreCompiledExpr = MvelHelper.compile(recallConfig.getTransScoreExpression());
                }
                else {
                    scoreCompiledExpr = cache.get(recallConfig.getTransScoreExpression(), MvelHelper::compile);
                }
            }
        }
        catch (Exception e) {
            LogUtil.error("init score expr failed", e);
        }
        return true;
    }

    @Override
    protected void preExecute() {
        super.preExecute();
        triggerParam = recallConfig.getTriggerParam();
    }

    protected ProcessContext getProcessContext() {
        return getAnonymousInput(ProcessContext.class, 0);
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = getProcessContext();
        List<TriggerItem> triggerItems = getTriggerItems(processContext);
        triggerKeys = extractTriggerKeys(triggerItems);

        AbstractESInvoker invoker = createESInvoker();
        invoker.setType(recallConfig.getType());
        ESInvokeParam invokeParam = buildInvokerParam(processContext);
        invokeParam.setTriggerItems(triggerItems);
        invoker.setInvokeParam(invokeParam);

        List<ESRecallItem> items = invokeTimedWait(processContext, invoker, recallConfig.getTimeout())
            .orElse(Collections.emptyList());
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("recall count:" + items.size());
        }
        ExposureUtils.ExposureFilterStats stats = new ExposureUtils.ExposureFilterStats();
        List<BasicRecallItem> recallItems = items.stream()
            .map(x -> transESItemToBasicRecallItem(processContext, x))
            .collect(Collectors.toList());
        recallItems = ExposureUtils.filter(processContext, recallItems, recallConfig.isRecallFilterByContent(),
                recallConfig.isRecallFilterByAuthor(), recallConfig.isRecallFilterBySku(),
                recallConfig.getRecallFilterExtFields(), recallConfig, stats);
        LogUtil.info("exposure filter stats context={} content={} author={} sku={} ext={}",
                stats.getContentFilterContext(), stats.getContentFilterCount(), stats.getAuthorFilterCount(),
                stats.getSkuFilterCount(), stats.getExtFieldFilterCount());
        List<SimpleDoc> rowData = recallItems.stream()
            .map(x -> new SimpleDoc(brBasicRecallItem, x))
            .collect(Collectors.toList());
        MaterialItems emitItem = new MaterialItems(rowData);
        ScorerUtils.transItemMatchScore(scoreCompiledExpr, processContext, emitItem);

        return emitOutputData(emitItem, 0, MaterialItems.class, emitItem.getOutputCount());
    }

    protected Set<String> extractTriggerKeys(List<TriggerItem> triggerItems) {
        if (CollectionUtils.isEmpty(triggerItems)) {
            return Collections.emptySet();
        }
        return triggerItems.stream()
            .map(TriggerItem::triggerKey)
            .filter(StringUtils::isNotEmpty)
            .collect(Collectors.toSet());
    }

    protected List<TriggerItem> getTriggerItems(ProcessContext processContext) {
        if (vertex.getAnonymousDependencySize() > 1) {
            MaterialItems items = getAnonymousInput(MaterialItems.class, 1);
            if (items != null) {
                return items.getTriggerItems();
            }
            else {
                return Collections.emptyList();
            }
        }
        return TriggerUtils.parseContextTrigger(triggerParam, processContext);
    }

    protected AbstractESInvoker createESInvoker() {
        return new LiveActivityESInvoker(recallConfig.getDataSource());
    }

    protected BasicRecallItem transESItemToBasicRecallItem(ProcessContext processContext, ESRecallItem esItem) {
        BasicRecallItem item = new BasicRecallItem();
        item.recallItemKey(esItem.itemKey());
        if (recallConfig.getType() == Type.sku) {
            item.recallItemId((String) esItem.extData().get("skuId"));
        }
        else if (recallConfig.getType() == Type.contentId) {
            // live 由fieldMapping确保字段名
            item.recallItemId((String) esItem.extData().get("liveId"));
            Object skuId = esItem.extData().get("skuId");
            if (skuId instanceof String) {
                item.subItemId((String) skuId);
            }
            else if (skuId instanceof List) {
                item.subItemId(ObjectMapperUtils.convertObj(skuId));
            }
            else {
                if (skuId != null) {
                    item.subItemId(esItem.extData().get("skuId").toString());
                }
            }
            item.authorId((String) esItem.extData().get("liveAuthorId"));
            Object status = esItem.extData().get("liveStatus");
            if (status == null) {
                item.status(null);
            }
            else {
                item.status(status.toString());
            }
            if (item.subItemId() != null) {
                item.recallItemKey(item.recallItemId() + "_" + item.subItemId());
            }
            else {
                item.recallItemKey(item.recallItemId());
            }
        }
        else if (recallConfig.getType() == Type.vid || recallConfig.getType() == Type.verticalVideo
                || recallConfig.getType() == Type.video) {
            // video
            String videoId = Optional.ofNullable((String) esItem.extData().get("videoId"))
                .filter(s -> !s.isEmpty())
                .orElse((String) esItem.extData().get("vid"));
            item.recallItemId(videoId);
            item.subItemId((String) esItem.extData().get("skuId"));
            item.authorId((String) esItem.extData().get("videoAuthorId"));
            item.status((String) esItem.extData().get("videoStatus"));
        }

        item.extData().putAll(esItem.extData());
        item.extData().putAll(esItem.extMultiValueData());
        item.matchName(recallConfig.getMatchName());
        Object poolId = ProcessContextUtil.getValueFromProcessContext(processContext, "pool_id").orElse(null);
        if (poolId instanceof String) {
            item.poolId((String) poolId);
        }
        else if (poolId instanceof List) {
            item.poolId(((List<?>) poolId).get(0).toString());
        }
        item.matchScore(esItem.matchScore());
        item.type(recallConfig.getType().getValue());
        item.matchPriority(recallConfig.getMatchPriority());
        JimInvokeResultParseUtils.patchRecallConfigValue(item, recallConfig.getRowConfig());

        // 设置 keyList：记录该 item 是根据 trigger 中的哪些条件查出来的
        setKeyListFromTrigger(item);

        return item;
    }

    /**
     * 设置 keyList：记录该 item 是根据 trigger 中的哪些条件查出来的 1. 从 recallConfig 获取 triggerParamName（ES
     * 查询字段名） 2. 通过 fieldMapping 找到对应的 ES 结果字段名（在 buildInvokerParam 中已确保映射存在） 3. 从
     * item.extData 取该字段值：若字段在 sourceIncludes 中则仅 get，否则 get 后从 extData 中 remove 4. 使用缓存的
     * triggerKeys（在 doProcess 中已提取），将字段值转为列表后与 triggerKeys 求交集 5. 将交集结果写入 item.keyList()
     */
    protected void setKeyListFromTrigger(BasicRecallItem item) {
        String triggerParamName = recallConfig.getTriggerParamName();
        if (StringUtils.isEmpty(triggerParamName)) {
            return;
        }

        // 使用缓存的 triggerKeys，如果为空则直接返回
        if (CollectionUtils.isEmpty(triggerKeys)) {
            return;
        }

        // 通过 fieldMapping 找到对应的 ES 结果字段名（在 buildInvokerParam 中已确保映射存在）
        Map<String, String> fieldMapping = recallConfig.getFieldMapping();
        String resultFieldName = triggerParamName;
        if (fieldMapping.containsKey(triggerParamName)) {
            resultFieldName = fieldMapping.get(triggerParamName);
        }

        // 从 item.extData 取该字段值，如果不在sourceIncludes里，说明是trigger debug加入的，所以删掉
        List<String> sourceIncludes = recallConfig.getSourceIncludes();
        boolean inSourceIncludes = sourceIncludes != null && sourceIncludes.contains(triggerParamName);
        Object fieldValue = inSourceIncludes ? item.extData().get(resultFieldName)
                : item.extData().remove(resultFieldName);
        if (fieldValue == null) {
            return;
        }

        // 统一转换为列表：支持 List 和 String（逗号分隔）两种格式
        List<String> esFieldValues = convertFieldValueToList(fieldValue);
        if (CollectionUtils.isEmpty(esFieldValues)) {
            return;
        }

        // 过滤掉不在 triggerKeys 里的值，保留交集
        List<String> keyList = esFieldValues.stream().filter(triggerKeys::contains).collect(Collectors.toList());

        // 将结果放入 item.keyList()
        if (!keyList.isEmpty()) {
            item.keyList(keyList);
        }
    }

    /**
     * 将字段值统一转换为字符串列表 支持 List 和 String（逗号分隔）两种格式
     */
    private List<String> convertFieldValueToList(Object fieldValue) {
        if (fieldValue == null) {
            return Collections.emptyList();
        }

        if (fieldValue instanceof List) {
            // 如果是列表：转换为字符串列表
            return ((List<?>) fieldValue).stream()
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        }
        else if (fieldValue instanceof String) {
            // 如果是字符串：尝试用逗号分割成列表
            String strValue = ((String) fieldValue).trim();
            if (strValue.isEmpty()) {
                return Collections.emptyList();
            }
            return Arrays.stream(strValue.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        }
        else {
            // 其他类型：转换为字符串
            String strValue = String.valueOf(fieldValue).trim();
            return strValue.isEmpty() ? Collections.emptyList() : Collections.singletonList(strValue);
        }
    }

    public ESInvokeParam buildInvokerParam(ProcessContext processContext) {

        List<ESFilterItem> processedFilterItems = ESFilterItem.fromProcessContext(recallConfig.getRequestFilterItems(),
                processContext);
        String triggerParamName = recallConfig.getTriggerParamName();

        // 从不可变的sourceIncludes创建可变的requestSourceFields
        List<String> requestSourceFields = null;
        if (recallConfig.getSourceIncludes() != null && !recallConfig.getSourceIncludes().isEmpty()) {
            requestSourceFields = new ArrayList<>(recallConfig.getSourceIncludes());
            if (StringUtils.isNotBlank(triggerParamName)) {
                requestSourceFields.add(triggerParamName);
            }
        }

        // 添加trigger字段映射
        Map<String, String> fieldMapping = recallConfig.getFieldMapping();
        Map<String, String> mutableFieldMapping = fieldMapping != null ? new HashMap<>(fieldMapping) : new HashMap<>();
        if (StringUtils.isNotBlank(triggerParamName) && !mutableFieldMapping.containsKey(triggerParamName)) {
            mutableFieldMapping.put(triggerParamName, triggerParamName);
        }

        return ESInvokeParam.builder()
            .processContext(processContext)
            .indexName(recallConfig.getIndexName())
            .returnCount(RecallParamUtils.getParamMatchCount(processContext, recallConfig))
            .sourceIncludes(recallConfig.getSourceIncludes())
            .requestSourceFields(requestSourceFields)
            .storedFields(recallConfig.getStoredFields())
            .needSource(recallConfig.getSourceIncludes() != null && !recallConfig.getSourceIncludes().isEmpty())
            .fieldMapping(mutableFieldMapping)
            .multiValueFields(recallConfig.getMultiValues())
            .pkField(recallConfig.getPkField())
            .fieldConfig(recallConfig.getFieldConfig())
            .searchFields(recallConfig.getSearchFields())
            .functionScoreConfig(recallConfig.getFunctionScoreConfig())
            .recallConfig(recallConfig)
            .invokeNodeId(vertex.getName())
            .processedFilterItems(
                    processedFilterItems != null ? Collections.unmodifiableList(processedFilterItems) : null)
            .esQueryScript(recallConfig.getEsQueryScript())
            .build();
    }

    protected Opt16<List<ESRecallItem>> invokeTimedWait(ProcessContext processContext, AbstractESInvoker invoker,
            int timeOut) {
        if (timeOut <= 0) {
            return invoker.doInvoke();
        }
        CompletableFuture<Opt16<List<ESRecallItem>>> future = null;
        try {
            ExecutorService service = (ExecutorService) ProcessContextUtil
                .getValueFromProcessContext(processContext, ConstantsConfig.BIZ_PROCESSOR_EXECUTOR)
                .get();
            future = CompletableFuture.supplyAsync(invoker::doInvoke, service);
            return future.get(timeOut, TimeUnit.MILLISECONDS);
        }
        catch (TimeoutException e) {
            LogUtil.warn("es invoker call timed out {} {}", vertex.getName(), timeOut);
            future.cancel(true);
        }
        catch (InterruptedException e) {
            LogUtil.error("es invoker {} call was interrupted", vertex.getName());
            Thread.currentThread().interrupt();
        }
        catch (ExecutionException e) {
            LogUtil.error("es invoker {} call error: ", vertex.getName(), e);
        }
        catch (Exception e) {
            LogUtil.error("unexpected error during es invoker {} call: ", vertex.getName(), e);
        }
        return Opt16.empty();
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.RECALL;
    }

}
