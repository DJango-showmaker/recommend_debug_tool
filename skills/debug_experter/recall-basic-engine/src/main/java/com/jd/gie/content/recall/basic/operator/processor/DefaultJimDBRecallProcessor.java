package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.lang.Opt;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.map.MapBuilder;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.NumberUtil;
import com.github.benmanes.caffeine.cache.Cache;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.data.JimValueType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.CommonJimDBInvoker;
import com.jd.gie.content.recall.basic.operator.third.es.BasicRecallDataSourceFactory;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RecallExposureConfig;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.gie.core.model.consts.StringPool;
import com.jd.gie.core.model.util.StrUtils;
import com.jd.gie.framework.common.cache.CacheManager;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.enums.Type;
import com.jd.gie.framework.common.config.operators.JimDbConfig;
import com.jd.gie.framework.common.util.CommonMethods;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.MvelHelper;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.gie.framework.common.util.ThreadUtils;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.gie.framework.infrastructure.third.JimDbMGetInvoker;
import com.jd.jim.cli.Cluster;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.math.NumberUtils;
import org.mvel2.MVEL;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.jd.gie.content.recall.basic.operator.third.AbstractInvoker.formatSourceName;
import static com.jd.gie.framework.common.config.consts.ConstantsFrame.MVEL_PREFIX;

@Slf4j
@Data
public class DefaultJimDBRecallProcessor extends FlowProcessor {

    private static final int DEFAULT_VERSION_INFO_CACHE_SECONDS = 60;

    /**
     * Use this key as a standard keyPattern placeholder: {__version_target_index_name__}.
     * The actual value injected into invokerParam.source() should remain the raw token
     * content.
     */
    protected static final String VERSION_TARGET_INDEX_NAME_KEY = "__version_target_index_name__";

    private static final String VERSION_FIELD_ACTIVE_TARGET_INDEX_VERSION = "activeTargetIndexVersion";

    private static final String VERSION_DETAIL_FIELD_TARGET_INDEX_NAME = "targetIndexName";

    private static final Map<String, VersionCacheEntry> VERSION_INFO_CACHE = new ConcurrentHashMap<>();

    private static final Map<String, AtomicBoolean> VERSION_INFO_REFRESHING = new ConcurrentHashMap<>();

    private static final ExecutorService VERSION_INFO_REFRESH_EXECUTOR = ThreadUtils.ioExecutorService();

    private int idx = CharSequenceUtil.INDEX_NOT_FOUND;

    protected Map<String, BiFunction<JimDbMGetInvoker.InvokerParam, SimpleDoc, Object>> keyReplace;

    protected Pair<String, List<CommonMethods.Parser>> valueReplace;

    @Getter
    protected CommonRecallConfig recallConfig = newRecallConfig();

    @Override
    public int config(Object originOption, Consumer<Object> option) {
        return super.config(originOption, option);
    }

    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        if (vertex.getAnonymousEmitSize() > 0) {
            vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        }
        else {
            vertex.getNamedEmit(0).declareType(MaterialItems.class);
        }
        return true;
    }

    protected CommonRecallConfig newRecallConfig() {
        return new CommonRecallConfig();
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        recallConfig.setOptionConfigKey(option());
        recallConfig.setDataSourceParamName(
                (String) processorConfig.getOrDefault(ConstantsConfig.DATA_SOURCE_PARAM_NAME, null));
        recallConfig.setDataSource((String) processorConfig.getOrDefault(ConstantsConfig.DATA_SOURCE, null));
        recallConfig.setKeyPattern((String) processorConfig.getOrDefault(ConstantsConfig.KEY_PATTERN, null));
        recallConfig.setKeyPatternParamName(
                (String) processorConfig.getOrDefault(ConstantsConfig.KEY_PATTERN_PARAM_NAME, null));
        recallConfig.setValuePattern((String) processorConfig.getOrDefault(ConstantsConfig.VALUE_PATTERN, null));
        recallConfig
            .setJimValueType(JimValueType.fromValue((String) processorConfig.get(ConstantsConfig.JIM_VALUE_TYPE)));
        recallConfig.setValuePatternParamName(
                (String) processorConfig.getOrDefault(ConstantsConfig.VALUE_PATTERN_PARAM_NAME, null));
        recallConfig.setShardNum(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.SHARD_NUM, "0"))));
        recallConfig.setRandomShardNum(NumberUtil
            .parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.RANDOM_SHARD_NUM, "0"))));
        recallConfig.setRandomShardResultNum(NumberUtil
            .parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.RANDOM_SHARD_RESULT_NUM, "0"))));
        recallConfig.setType(Type
            .getValue(NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TYPE, "0")))));
        recallConfig.setTimeout(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TIMEOUT, "0"))));
        recallConfig.setBatchSize(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.BATCH_SIZE, "-1"))));
        recallConfig.setJimDbSource((String) processorConfig.getOrDefault(ConstantsConfig.JIMDB_SOURCE, null));

        recallConfig
            .setRecallFilterByContent((Boolean) processorConfig.getOrDefault(ConstantsConfig.FILTER_DIM_CONTENT, true));
        recallConfig
            .setRecallFilterByAuthor((Boolean) processorConfig.getOrDefault(ConstantsConfig.FILTER_DIM_AUTHOR, false));
        recallConfig.setRecallFilterBySku((Boolean) processorConfig.getOrDefault(ConstantsConfig.FILTER_DIM_SKU, true));
        recallConfig.setRecallFilterExtFields(
                (Map<String, String>) processorConfig.getOrDefault(ConstantsConfig.FILTER_DIM_EXT_FIELDS, null));

        recallConfig.setRecallExposureConfig(
                JSON.parseObject(JSON.toJSONString(processorConfig.get(ConstantsConfig.RECALL_EXPOSURE_CONFIG)),
                        RecallExposureConfig.class));

        recallConfig.setRowConfig((Map<String, Object>) processorConfig.getOrDefault(ConstantsConfig.ROW_CONFIG, null));
        recallConfig.setPoolIdKey((String) processorConfig.getOrDefault(ConstantsConfig.POOL_ID_KEY, null));
        Object versionInfoKey = processorConfig.get(ConstantsConfig.VERSION_INFO_KEY);
        Object versionInfoDataSource = processorConfig.get(ConstantsConfig.VERSION_INFO_DATA_SOURCE);
        Object versionInfoCacheSeconds = processorConfig.getOrDefault(ConstantsConfig.VERSION_INFO_CACHE_SECONDS,
                String.valueOf(DEFAULT_VERSION_INFO_CACHE_SECONDS));
        recallConfig.setVersionInfoKey((String) versionInfoKey);
        recallConfig.setVersionInfoDataSource((String) versionInfoDataSource);
        recallConfig.setVersionInfoCacheSeconds(NumberUtil.parseInt(String.valueOf(Objects
            .requireNonNullElse(versionInfoCacheSeconds, String.valueOf(DEFAULT_VERSION_INFO_CACHE_SECONDS)))));
        recallConfig.setIgnoreFormatMissingValue(
                "true".equals(processorConfig.getOrDefault(ConstantsConfig.IGNORE_FORMAT_MISSING_VALUE, null)));
        recallConfig
            .setExtraFields(Opt16.ofNullable((List<String>) processorConfig.get(ConstantsConfig.RECALL_EXTRA_FIELDS))
                .map(HashSet::new)
                .orElse(null));
        recallConfig
            .setNeedDupExtData((Boolean) processorConfig.getOrDefault(ConstantsConfig.NEED_DUP_EXT_DATA, false));
        recallConfig.setOutputDefaultExtraFields(
                "true".equals(processorConfig.getOrDefault(ConstantsConfig.OUTPUT_DEFAULT_EXTRA_FIELDS, null)));

        boolean cache = "true".equals(processorConfig.getOrDefault(ConstantsConfig.CACHE, null));
        recallConfig.setCache(cache);
        if (recallConfig.getCache()) {
            Object cacheConfig = processorConfig.getOrDefault("cacheConfig", null);
            if (cacheConfig != null) {
                recallConfig
                    .setCacheConfig(JSON.parseObject(JSON.toJSONString(cacheConfig), CacheManager.CacheConfig.class));
            }
            else {
                CacheManager.CacheConfig config = new CacheManager.CacheConfig();
                config.setCacheName(vertex.getName());
                config.setExpireAfterWrite(3);
                recallConfig.setCacheConfig(config);
            }
        }

        recallConfig.setValuePatternCacheConfig(new CacheManager.CacheConfig());
        recallConfig.getValuePatternCacheConfig().setCacheName("jimdb_value_pattern_cache");
        recallConfig.setKeyPatternCacheConfig(new CacheManager.CacheConfig());
        recallConfig.getKeyPatternCacheConfig().setCacheName("jimdb_key_pattern_cache");

        recallConfig.setFilterContextData(
                "true".equals(processorConfig.getOrDefault(ConstantsConfig.FILTER_CONTEXT_DATA, "true")));

        return recallConfig;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        recallConfig = (CommonRecallConfig) config;
        keyReplace = initReplaceKeys(recallConfig);
        valueReplace = initValuePattern(recallConfig);
        return true;
    }

    protected Map<String, BiFunction<JimDbMGetInvoker.InvokerParam, SimpleDoc, Object>> initReplaceKeys(
            CommonRecallConfig recallConfig) {
        String keyPattern = getKeyPattern(recallConfig);
        if (keyPattern == null) {
            return null;
        }

        if (recallConfig.getKeyPatternCacheConfig() != null) {
            Cache<String, Map<String, BiFunction<JimDbMGetInvoker.InvokerParam, SimpleDoc, Object>>> cache = CacheManager
                .getInstance()
                .getCache(recallConfig.getKeyPatternCacheConfig());
            if (null == cache) {
                return doInitReplaceKeys(keyPattern);
            }
            else {
                return cache.get(keyPattern, this::doInitReplaceKeys);
            }
        }
        else {
            return doInitReplaceKeys(keyPattern);
        }
    }

    protected String getKeyPattern(CommonRecallConfig recallConfig) {
        String keyPattern = null;
        if (recallConfig.getKeyPatternParamName() != null) {
            ProcessContext context = vertex.getGraphContext(ProcessContext.class);
            keyPattern = (String) ProcessContextUtil
                .getValueFromProcessContext(context, recallConfig.getKeyPatternParamName())
                .orElse(null);
        }
        keyPattern = keyPattern != null ? keyPattern : recallConfig.getKeyPattern();
        if (keyPattern == null) {
            return null;
        }

        idx = Opt.ofNullable(keyPattern)
            .map(s -> s.indexOf("]%"))
            .filter(index -> index != -1)
            .orElse(NumberUtils.INTEGER_MINUS_ONE);
        keyPattern = idx != CharSequenceUtil.INDEX_NOT_FOUND ? keyPattern.substring(idx + 2) : keyPattern;
        return keyPattern;
    }

    protected Map<String, BiFunction<JimDbMGetInvoker.InvokerParam, SimpleDoc, Object>> doInitReplaceKeys(
            String keyPattern) {
        return StrUtils.extractBracesContent(keyPattern)
            .stream()
            .collect(Collectors.toMap(Function.identity(),
                    k -> (JimDbMGetInvoker.InvokerParam invokerParam, SimpleDoc r) -> getContextValue(invokerParam, k)
                        .peek(obj -> addInvokeSourceValue(invokerParam, obj, formatSourceName(k)))
                        .or(() -> Opt16.ofNullable(r)
                            .flatMap(row -> Opt16.ofNullable(row.getFieldValue(CharSequenceUtil.nullToEmpty(k)))))
                        .or(() -> {
                            LogUtil.info("jimDb keyPattern: {} not found, substituting with empty string", k);
                            if (TraceUtils.isTraceDebug()) {
                                TraceUtils.addTraceLog(String.format(
                                        "%s jimDb keyPattern: %s not found, substituting with empty string",
                                        ContextUtils.getNodeId(), k));
                            }
                            return Opt16.of(StringPool.EMPTY);
                        }),
                    (v1, v2) -> v2));

    }

    protected void addInvokeSourceValue(JimDbMGetInvoker.InvokerParam invokerParam, Object obj, String key) {
        if (!(obj instanceof Collections)) {
            invokerParam.source().put(key, obj);
        }
    }

    protected Opt16<Object> getContextValue(JimDbMGetInvoker.InvokerParam invokerParam, String key) {
        Object sourceValue = invokerParam.source().get(key);
        if (sourceValue != null) {
            return Opt16.ofNullable(sourceValue);
        }
        return getValueFromProcessContext(invokerParam, key);
    }

    protected Pair<String, List<CommonMethods.Parser>> initValuePattern(CommonRecallConfig recallConfig) {
        String pattern = getValuePattern(recallConfig);
        if (pattern == null) {
            throw new RuntimeException(vertex.getName() + " pattern is null");
        }
        // 开启cache
        if (recallConfig.getValuePatternCacheConfig() != null) {
            Cache<String, Pair<String, List<CommonMethods.Parser>>> cache = CacheManager.getInstance()
                .getCache(recallConfig.getValuePatternCacheConfig());
            if (null == cache) {
                return CommonMethods.parsePattern(pattern);
            }
            else {
                return cache.get(pattern, CommonMethods::parsePattern);
            }
        }
        else {
            return CommonMethods.parsePattern(pattern);
        }
    }

    protected String getValuePattern(CommonRecallConfig recallConfig) {
        String valuePattern = null;
        if (recallConfig.getValuePatternParamName() != null) {
            ProcessContext context = vertex.getGraphContext(ProcessContext.class);
            valuePattern = (String) ProcessContextUtil
                .getValueFromProcessContext(context, recallConfig.getValuePatternParamName())
                .orElse(null);
        }
        return valuePattern != null ? valuePattern : recallConfig.getValuePattern();
    }

    public static Opt16<Object> getValueFromProcessContext(JimDbMGetInvoker.InvokerParam invokerParam, String key) {
        String k = CharSequenceUtil.subBefore(key, StringPool.C_COLON, true);
        if (CharSequenceUtil.startWith(k, MVEL_PREFIX)) {
            return Opt16.ofTry(() -> MVEL.executeExpression(MvelHelper.compileWithPrefix(k),
                    invokerParam.mvelQueryKeys().isEmpty() ? MvelHelper.createMvelContext(invokerParam.processContext())
                            : MvelHelper.createMvelContext(invokerParam.processContext(),
                                    MapBuilder.create(invokerParam.mvelQueryKeys()))));
        }
        else {
            return ProcessContextUtil.getValueFromProcessContext(invokerParam.processContext(), k);
        }
    }

    @Override
    protected void preExecute() {
        super.preExecute();
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = vertex.getAnonymousDependency(0).getTarget().getValue(ProcessContext.class);

        CommonJimDBInvoker invoker = getInvoker(processContext);
        invoker.setType(recallConfig.getType());
        invoker.setTimeout(recallConfig.getTimeout());
        if (recallConfig.getBatchSize() > 0) {
            invoker.setBatchSize(recallConfig.getBatchSize());
        }
        invoker.setBizId(processContext.getBizId());
        MatchDocs<SimpleDoc> result = invoker.doInvoke().orElse(MatchDocs.EMPTY_DOCS);
        if (log.isInfoEnabled()) {
            LogUtil.info("recall count:{}", result.getData().size());
        }
        MaterialItems emitIem = new MaterialItems(result.getData());
        return emitOutputData(emitIem, 0, MaterialItems.class, emitIem.getOutputCount());
    }

    protected BasicRecallInvokeParam buildInvokerParam(ProcessContext processContext) {
        BasicRecallInvokeParam invokerParam = new BasicRecallInvokeParam();
        invokerParam.basicRecallKeyReplace(keyReplace);
        invokerParam.valueReplace(valueReplace);
        invokerParam.shardNum(recallConfig.getShardNum());
        invokerParam.keyPattern(getKeyPattern(recallConfig));
        invokerParam.valuePattern(recallConfig.getValuePattern());
        invokerParam.randomShardNum(recallConfig.getRandomShardNum());
        invokerParam.randomShardResultNum(recallConfig.getRandomShardResultNum());
        invokerParam.cache(recallConfig.getCache());
        invokerParam.cacheConfig(recallConfig.getCacheConfig());
        invokerParam.processContext(processContext);
        invokerParam.rowConfig(recallConfig.getRowConfig());
        invokerParam.poolIdKey(recallConfig.getPoolIdKey());
        invokerParam.extraFields(recallConfig.getExtraFields());
        invokerParam.outputDefaultExtraFields(recallConfig.isOutputDefaultExtraFields());
        invokerParam.recallConfig(recallConfig);
        injectVersionPrefix(invokerParam, processContext);
        return invokerParam;
    }

    protected void injectVersionPrefix(BasicRecallInvokeParam invokerParam, ProcessContext processContext) {
        String versionInfoKey = recallConfig.getVersionInfoKey();
        if (CharSequenceUtil.isBlank(versionInfoKey)) {
            return;
        }
        String dataSource = Objects.requireNonNullElse(recallConfig.getVersionInfoDataSource(),
                recallConfig.getDataSource(processContext));
        String targetIndexName = getTargetIndexName(dataSource, versionInfoKey, Objects
            .requireNonNullElse(recallConfig.getVersionInfoCacheSeconds(), DEFAULT_VERSION_INFO_CACHE_SECONDS));
        if (CharSequenceUtil.isBlank(targetIndexName)) {
            LogUtil.warn("version targetIndexName empty, dataSource={}, versionInfoKey={}, node={}", dataSource,
                    versionInfoKey, vertex.getName());
            return;
        }
        invokerParam.source().put(VERSION_TARGET_INDEX_NAME_KEY, targetIndexName);
    }

    protected String getTargetIndexName(String dataSource, String versionInfoKey, int cacheSeconds) {
        String cacheKey = dataSource + "::" + versionInfoKey;
        VersionCacheEntry cached = VERSION_INFO_CACHE.get(cacheKey);
        if (cached == null) {
            String targetIndexName = loadTargetIndexName(dataSource, versionInfoKey);
            if (CharSequenceUtil.isNotBlank(targetIndexName)) {
                VERSION_INFO_CACHE.put(cacheKey, new VersionCacheEntry(targetIndexName, cacheSeconds));
                LogUtil.info("init version info cache success, dataSource={}, versionInfoKey={}, targetIndexName={}",
                        dataSource, versionInfoKey, targetIndexName);
            }
            else {
                LogUtil.error("init version info cache failed, dataSource={}, versionInfoKey={}", dataSource,
                        versionInfoKey);
            }
            return targetIndexName;
        }

        if (!cached.isExpired()) {
            return cached.targetIndexName;
        }

        triggerAsyncRefresh(cacheKey, dataSource, versionInfoKey, cacheSeconds, cached.targetIndexName);
        return cached.targetIndexName;
    }

    private void triggerAsyncRefresh(String cacheKey, String dataSource, String versionInfoKey, int cacheSeconds,
            String oldTargetIndexName) {
        AtomicBoolean refreshing = VERSION_INFO_REFRESHING.computeIfAbsent(cacheKey, key -> new AtomicBoolean(false));
        if (!refreshing.compareAndSet(false, true)) {
            return;
        }
        VERSION_INFO_REFRESH_EXECUTOR.execute(() -> {
            try {
                String targetIndexName = loadTargetIndexName(dataSource, versionInfoKey);
                if (CharSequenceUtil.isBlank(targetIndexName)) {
                    LogUtil.warn(
                            "async refresh version info failed, keep stale cache, dataSource={}, versionInfoKey={}",
                            dataSource, versionInfoKey);
                    return;
                }
                if (CharSequenceUtil.isNotBlank(oldTargetIndexName) && !targetIndexName.equals(oldTargetIndexName)) {
                    LogUtil.info(
                            "version targetIndexName changed asynchronously, dataSource={}, versionInfoKey={}, oldTargetIndexName={}, newTargetIndexName={}",
                            dataSource, versionInfoKey, oldTargetIndexName, targetIndexName);
                }
                VERSION_INFO_CACHE.put(cacheKey, new VersionCacheEntry(targetIndexName, cacheSeconds));
            }
            catch (Exception e) {
                log.warn("async refresh version info failed, dataSource={}, versionInfoKey={}", dataSource,
                        versionInfoKey, e);
            }
            finally {
                refreshing.set(false);
            }
        });
    }

    protected String loadTargetIndexName(String dataSource, String versionInfoKey) {
        try {
            Opt16<JimDbConfig> configOpt = JsonUtils
                .getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(), dataSource, JimDbConfig.class);
            if (!configOpt.isPresent()) {
                LogUtil.warn("version info datasource config missing, dataSource={}, versionInfoKey={}", dataSource,
                        versionInfoKey);
                return null;
            }
            Cluster cluster = configOpt
                .map(config -> (Cluster) BasicRecallDataSourceFactory
                    .getDataSourceClient(BasicRecallDataSourceType.JIMDB, config))
                .orElse(null);
            if (cluster == null) {
                LogUtil.warn("version info cluster init failed, dataSource={}, versionInfoKey={}", dataSource,
                        versionInfoKey);
                return null;
            }
            Map<String, String> versionInfo = cluster.hGetAll(versionInfoKey);
            if (versionInfo == null || versionInfo.isEmpty()) {
                return null;
            }
            String version = versionInfo.get(VERSION_FIELD_ACTIVE_TARGET_INDEX_VERSION);
            if (CharSequenceUtil.isBlank(version)) {
                return null;
            }
            String detailKey = versionInfo.get(version);
            if (CharSequenceUtil.isBlank(detailKey)) {
                return null;
            }
            List<String> values = cluster.mGet(new String[] { detailKey });
            if (values == null || values.isEmpty() || CharSequenceUtil.isBlank(values.get(0))) {
                return null;
            }
            JSONObject detailJson = JSON.parseObject(values.get(0));
            if (detailJson == null) {
                return null;
            }
            String targetIndexName = detailJson.getString(VERSION_DETAIL_FIELD_TARGET_INDEX_NAME);
            if (CharSequenceUtil.isNotBlank(targetIndexName)) {
                return targetIndexName;
            }
            return null;
        }
        catch (Exception e) {
            log.warn("load version info failed, dataSource={}, versionInfoKey={}", dataSource, versionInfoKey, e);
            return null;
        }
    }

    private static class VersionCacheEntry {

        private final String targetIndexName;

        private final long expireAtMillis;

        private VersionCacheEntry(String targetIndexName, int cacheSeconds) {
            this.targetIndexName = targetIndexName;
            int ttlSeconds = cacheSeconds > 0 ? cacheSeconds : DEFAULT_VERSION_INFO_CACHE_SECONDS;
            this.expireAtMillis = System.currentTimeMillis() + ttlSeconds * 1000L;
        }

        private boolean isExpired() {
            return System.currentTimeMillis() >= expireAtMillis;
        }

    }

    protected CommonJimDBInvoker getInvoker(ProcessContext processContext) {
        return new CommonJimDBInvoker(recallConfig.getDataSource(processContext), buildInvokerParam(processContext));
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.RECALL;
    }

}
