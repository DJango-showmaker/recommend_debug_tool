package com.jd.gie.content.recall.basic.operator.third;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.ArrayUtil;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.jd.framework.thread.core.spring.DongThreadPoolTaskExecutorBean;
import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.data.JimDBValuePatternFormat;
import com.jd.gie.content.recall.basic.model.data.JimValueType;
import com.jd.gie.content.recall.basic.operator.third.es.BasicRecallDataSourceFactory;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.core.model.consts.StringPool;
import com.jd.gie.framework.common.config.enums.Type;
import com.jd.gie.framework.common.config.operators.DataSourceConfig;
import com.jd.gie.framework.common.config.operators.JimDbConfig;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.*;
import com.jd.gie.framework.common.util.spring.SpringUtils;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.gie.framework.infrastructure.third.JimDbMGetInvoker.InvokerParam;
import com.jd.jim.cli.Cluster;
import com.jd.jim.cli.exception.JimException;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import one.util.streamex.IntStreamEx;
import one.util.streamex.StreamEx;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.*;
import static java.util.concurrent.TimeUnit.MILLISECONDS;

@Slf4j
public class CommonJimDBInvoker extends AbstractInvoker<InvokerParam, MatchDocs<SimpleDoc>, MatchDocs<SimpleDoc>> {

    private static final Random random = new Random();

    static final ExecutorService JIMDB_EXECUTOR = ThreadUtils.ioExecutorService(40, 160, new ArrayBlockingQueue<>(500),
            "bizJimdbExecutor");

    private ExecutorService jimDBExecutor;

    protected static final String jimdbRequestUmpKey = "recall.basic.jimdb.get";

    protected static final String jimdbBatchRequestUmpKey = "recall.basic.jimdb.batch.get";

    protected static final String cacheHitUmpKey = "recall.basic.jimdb.cache.hit";

    protected static final String cacheHitRequestUmpKey = "recall.basic.jimdb.cache.req.hit";

    protected static final String cacheSizeUmpKey = "recall.basic.jimdb.cache.size";

    protected static final String responseProcessUmpKey = "recall.basic.jimdb.response.process";

    protected static final String responseCountUmpKey = "recall.basic.jimdb.response.count";

    protected static final String responseCountBeforeTruncateUmpKey = "recall.basic.jimdb.response.before.truncate";

    protected static final String getJimResultUmpKey = "recall.basic.jimdb.request.result";

    protected static final String getJimKeyEmptyRatioUmpKey = "recall.basic.jimdb.request.keys.empty.ratio";

    protected static final String dupJimResultPhaseSecondUmpKey = "recall.basic.jimdb.dup.result.phase.2";

    protected static final String dupJimResultCountPhaseFirstUmpKey = "recall.basic.jimdb.dup.count.phase.1";

    protected static final String dupJimResultCountPhaseSecondUmpKey = "recall.basic.jimdb.dup.count.phase.2";

    @Setter
    @Getter
    protected Type type;

    @Setter
    @Getter
    protected TriggerType triggerType;

    private String dataSource;

    @Getter
    private Cluster service;

    private DataSourceConfig jimDbConfig;

    @Getter
    protected BasicRecallInvokeParam basicInvokeParam;

    @Setter
    private int batchSize = 30;

    @Setter
    private int timeout = 25;

    private boolean logSearchKey = false;

    public CommonJimDBInvoker() {
    }

    public CommonJimDBInvoker(String jimDbSource, BasicRecallInvokeParam invokeParam) {
        dataSource = jimDbSource;
        this.basicInvokeParam = invokeParam;
        try {
            DongThreadPoolTaskExecutorBean executorService = SpringUtils.getBean("bizJimdbExecutor");
            if (executorService != null) {
                jimDBExecutor = executorService.getThreadPoolExecutor();
            }
            else {
                jimDBExecutor = JIMDB_EXECUTOR;
            }
        }
        catch (Exception e) {
            LogUtil.warn("build jimdb thread pool failed, use default", e);
            jimDBExecutor = JIMDB_EXECUTOR;
        }
    }

    @Override
    public InvokerParam requestParse() {
        String[] queryKeys = Opt16.ofBlankAble(basicInvokeParam.keyPattern()).stream().flatMap(s -> {
            List<Object> replaceIndex = StringUtils.findReplaceIndex(s);
            return CollUtil.isEmpty(getContextDataItems())
                    ? StreamEx.of(s).flatMap(x -> replaceKeyPlaceholders(x, replaceIndex, null).stream())
                    : getContextDataItems().stream().flatMap(r -> replaceKeyPlaceholders(s, replaceIndex, r).stream());
        }).distinct().toArray(String[]::new);
        basicInvokeParam.rowSource()
            .addAll(StreamEx.of(queryKeys)
                .map(x -> basicInvokeParam.keySourceMap().get(x))
                .collect(Collectors.toList()));
        return basicInvokeParam.queryKeys(randomShardKeys(basicInvokeParam, queryKeys, basicInvokeParam.shardNum(),
                basicInvokeParam.randomShardNum()));
    }

    protected List<String> replaceKeyPlaceholders(String pattern, List<Object> replaceIndex, SimpleDoc doc) {
        List<Map<String, Object>> sourceMapList = new ArrayList<>();
        List<String> strList = formatJimKeyFromContext(pattern, replaceIndex, doc, sourceMapList);
        if (!sourceMapList.isEmpty()) {
            if (strList.size() != sourceMapList.size()) {
                LogUtil.info("replace placeholder key result wrong {} {} {}", strList.size(), sourceMapList.size(),
                        pattern);
                throw new RuntimeException("replace placeholder key result wrong " + strList.size() + " "
                        + sourceMapList.size() + " " + pattern);
            }
            basicInvokeParam.keySourceMap()
                .putAll(IntStream.range(0, sourceMapList.size())
                    .boxed()
                    .peek(x -> addSourceValue(sourceMapList.get(x), strList.get(x), doc))
                    .collect(Collectors.toMap(strList::get, sourceMapList::get, (v1, v2) -> v1)));
        }
        else {
            // 支持无占位符jim key
            basicInvokeParam.keySourceMap()
                .putAll(IntStream.range(0, strList.size())
                    .boxed()
                    .peek(x -> addSourceValue(Collections.emptyMap(), strList.get(x), doc))
                    .collect(Collectors.toMap(strList::get, x -> Collections.emptyMap(), (v1, v2) -> v1)));
        }
        return strList;
    }

    protected List<String> formatJimKeyFromContext(String pattern, List<Object> replaceIndex, SimpleDoc doc,
            List<Map<String, Object>> sourceMapList) {
        return StringFormatUtils.format(pattern, replaceIndex,
                Maps.transformValues(basicInvokeParam.basicRecallKeyReplace(), f -> f.apply(basicInvokeParam, doc)),
                false, UnaryOperator.identity(), sourceMapList);

    }

    public List<SimpleDoc> getContextDataItems() {
        return Opt16.ofNullable(basicInvokeParam.rows())
            .map(lst -> lst.stream().map(SimpleDoc::convertFromRow).collect(Collectors.toList()))
            .orElse(Collections.emptyList());
    }

    protected void addSourceValue(Map<String, Object> valueMap, String key, SimpleDoc doc) {
        if (doc == null) {
            basicInvokeParam.source().putAll(valueMap);
        }
    }

    protected String[] randomShardKeys(InvokerParam invokerParam, String[] queryKeys, int shardNum,
            int randomShardNum) {
        if (shardNum <= 0) {
            return queryKeys;
        }

        int[] shardIndices;
        if (randomShardNum > 0 && randomShardNum < shardNum) {
            List<Integer> allShards = IntStream.range(0, shardNum).boxed().collect(Collectors.toList());
            List<Integer> sampledShards = randomSample(allShards, randomShardNum);
            shardIndices = sampledShards.stream().mapToInt(Integer::intValue).toArray();
        }
        else {
            shardIndices = IntStream.range(0, shardNum).toArray();
        }

        int totalSize = queryKeys.length * shardIndices.length;
        String[] result = new String[totalSize];
        List<Map<String, Object>> rowSource = invokerParam.rowSource();
        if (CollectionUtils.isEmpty(rowSource)) {
            rowSource = Collections.singletonList(invokerParam.source());
        }

        List<Map<String, Object>> newRowSource = new ArrayList<>(totalSize);

        int resultIndex = 0;
        for (int shardIndex : shardIndices) {
            String shardSuffix = StringPool.UNDERSCORE + shardIndex;
            for (int i = 0; i < queryKeys.length; i++) {
                String queryKey = queryKeys[i];
                newRowSource.add(rowSource.get(i));
                result[resultIndex++] = queryKey + shardSuffix;
            }
        }

        invokerParam.rowSource().clear();
        invokerParam.rowSource().addAll(newRowSource);
        return result;
    }

    private static <T> List<T> randomSample(List<T> list, int n) {
        if (n > list.size()) {
            throw new IllegalArgumentException("sample size cannot be greater than list size");
        }
        if (n <= 0) {
            return new ArrayList<>();
        }

        List<T> sourceList = new ArrayList<>(list);
        List<T> sampledList = new ArrayList<>(n);

        for (int i = 0; i < n; i++) {
            int randomIndex = i + random.nextInt(sourceList.size() - i);
            T temp = sourceList.get(i);
            sourceList.set(i, sourceList.get(randomIndex));
            sourceList.set(randomIndex, temp);
        }

        for (int i = 0; i < n; i++) {
            sampledList.add(sourceList.get(i));
        }

        return sampledList;
    }

    @Override
    public String getDataSource() {
        return dataSource;
    }

    @Override
    public Opt16<MatchDocs<SimpleDoc>> doInvoke() {
        if (jimDbConfig != null) {
            service = BasicRecallDataSourceFactory.getDataSourceClient(BasicRecallDataSourceType.JIMDB, jimDbConfig);
            return super.doInvoke();
        }
        else {
            Opt16<JimDbConfig> configOpt = JsonUtils
                .getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(), dataSource, JimDbConfig.class);
            if (configOpt.isPresent()) {
                service = configOpt
                    .map(config -> BasicRecallDataSourceFactory
                        .<Cluster>getDataSourceClient(BasicRecallDataSourceType.JIMDB, config))
                    .orElseThrow(RuntimeException::new, "构建jimdb client失败, dataSource:" + dataSource);
                return super.doInvoke();
            }
            else {
                LogUtil.error("Failed to get jimdb config, dataSource:{}", dataSource);
                return Opt16.empty();
            }
        }
    }

    @Override
    public Opt16<MatchDocs<SimpleDoc>> invoke(InvokerParam invokerParam) {
        this.basicInvokeParam = (BasicRecallInvokeParam) invokerParam;
        return Opt16.ofNullable(invokerParam.queryKeys())
            .filter(arr -> arr.length > 0)
            .map(arr -> batchSize <= 0 || arr.length <= batchSize ? getJimResult(basicInvokeParam.queryKeys())
                    : processBatchTasks(invokerParam.queryKeys()));
    }

    private MatchDocs<SimpleDoc> processBatchTasks(String[] arr) {
        if (basicInvokeParam.cache() && basicInvokeParam.recallConfig().isUseJimNewCache()) {
            CommonCacheWrapper<String, MatchDocs<SimpleDoc>> cache = CommonCacheFactory.getInstance()
                .getCache(basicInvokeParam.cacheConfig());
            if (null == cache) {
                return doProcessBatchTasks(arr);
            }
            else {
                List<String> keys = Arrays.asList(arr);
                List<Integer> reqCacheStats = new ArrayList<>();
                reqCacheStats.add(keys.size());
                List<String> noCacheKeysWrapper = new ArrayList<>();
                Map<String, MatchDocs<SimpleDoc>> valueMap = cache.getAll(keys, nokeys -> {
                    List<String> currentNoCacheKeys = Lists.newArrayList(nokeys);
                    if (TraceUtils.isTraceDebug()) {
                        noCacheKeysWrapper.addAll(currentNoCacheKeys);
                    }
                    String[] tempArr = currentNoCacheKeys.toArray(new String[0]);
                    reqCacheStats.add(nokeys.size());
                    Map<String, MatchDocs<SimpleDoc>> rows = batchGetMatchDocs(tempArr);
                    return currentNoCacheKeys.stream()
                        .filter(rows::containsKey)
                        .collect(Collectors.toMap(x -> x, rows::get));
                });
                if (TraceUtils.isTraceDebug()) {
                    List<String> cacheKeysWrapper = Arrays.asList(arr);
                    LogUtil.info("cached key count:%s",
                            cacheKeysWrapper.stream().filter(x -> !noCacheKeysWrapper.contains(x)).count());
                    LogUtil.info("query key count:%s", noCacheKeysWrapper.size());
                }
                reqCacheStats.add(Math.toIntExact(cache.estimatedSize()));
                MonitorUtils.reportCacheHit(reqCacheStats, cacheHitUmpKey, cacheSizeUmpKey);
                return formatJimResult(arr, valueMap);
            }
        }
        else {
            return doProcessBatchTasks(arr);
        }
    }

    private MatchDocs<SimpleDoc> doProcessBatchTasks(String[] arr) {
        if (timeout < 0) {
            LogUtil.error("Negative timeout, timeout: {}", timeout);
            return MatchDocs.EMPTY_DOCS;
        }
        try {
            List<String[]> batchSubKeysList = IntStreamEx.range(0, (arr.length + batchSize - 1) / batchSize)
                .mapToObj(i -> {
                    int start = i * batchSize;
                    int end = Math.min(start + batchSize, arr.length);
                    return ArrayUtil.sub(arr, start, end);
                })
                .toList();

            List<Future<Map<String, MatchDocs<SimpleDoc>>>> jimResultList = jimDBExecutor
                .invokeAll(batchSubKeysList.stream()
                    .map(x -> (Callable<Map<String, MatchDocs<SimpleDoc>>>) () -> getJimRowResult(x))
                    .collect(Collectors.toList()), timeout, MILLISECONDS);

            Map<String, MatchDocs<SimpleDoc>> jimRowResult = IntStreamEx.range(0, batchSubKeysList.size())
                .mapToObj(x -> {
                    String[] keys = batchSubKeysList.get(x);
                    Future<Map<String, MatchDocs<SimpleDoc>>> jimResult = jimResultList.get(x);
                    return Pair.of(keys, jimResult);
                })
                .map(x -> safeGetFuture(x.getValue(), x.getKey()))
                .flatMap(x -> x.entrySet().stream())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
            return formatJimResult(arr, jimRowResult);
        }
        catch (RejectedExecutionException e) {
            LogUtil.error("Executor rejected", e);
            return MatchDocs.EMPTY_DOCS;
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LogUtil.error("Execution interrupted", e);
            return MatchDocs.EMPTY_DOCS;
        }
    }

    private Map<String, MatchDocs<SimpleDoc>> batchGetMatchDocs(String[] arr) {
        try {
            List<String[]> batchSubKeysList = IntStreamEx.range(0, (arr.length + batchSize - 1) / batchSize)
                .mapToObj(i -> {
                    int start = i * batchSize;
                    int end = Math.min(start + batchSize, arr.length);
                    return ArrayUtil.sub(arr, start, end);
                })
                .toList();

            List<Future<Map<String, MatchDocs<SimpleDoc>>>> jimResultList = jimDBExecutor
                .invokeAll(batchSubKeysList.stream()
                    .map(x -> (Callable<Map<String, MatchDocs<SimpleDoc>>>) () -> getMatchDocs(x))
                    .collect(Collectors.toList()), timeout, MILLISECONDS);

            return IntStreamEx.range(0, batchSubKeysList.size()).mapToObj(x -> {
                String[] keys = batchSubKeysList.get(x);
                Future<Map<String, MatchDocs<SimpleDoc>>> jimResult = jimResultList.get(x);
                return Pair.of(keys, jimResult);
            })
                .map(x -> safeGetFuture(x.getValue(), x.getKey()))
                .flatMap(x -> x.entrySet().stream())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        }
        catch (RejectedExecutionException e) {
            LogUtil.error("Executor rejected", e);
            return Collections.emptyMap();
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LogUtil.error("Execution interrupted", e);
            return Collections.emptyMap();
        }
    }

    private List<String> mGet(String[] r) {
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(RecallMonitorUtils.getEnvUmpKey(jimdbRequestUmpKey),
                ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()),
                MetricTag.of("dataSource", dataSource));
        try {
            return getService().mGet(r);
        }
        catch (Exception e) {
            MertricProvider.faultWatcher(watcher);
            // jim sdk client里对于超时异常处理 throw new JimException(String.format("mget timeout
            // because of [%s]", future.getMatrix()), ex);
            // 并没有用TimeOutException作为cause来触发异常
            if (e instanceof JimException && (e.toString().toLowerCase().contains("timeout")
                    || e.toString().toLowerCase().contains("interrupted"))) {
                if (basicInvokeParam.recallConfig().getProcessorType() == ProcessorType.CONTEXT) {
                    PVLogInfoUtils.log("read jimdb timeout, keys", Arrays.toString(r));
                }
                TrivialLogUtil.warn("{} {} read jimdb {} timeout", ContextUtils.getNodeId(), ContextUtils.getGraphId(),
                        dataSource);
                return Optional.ofNullable(r)
                    .map(lengthArray -> IntStream.range(0, lengthArray.length)
                        .mapToObj(index -> (String) null)
                        .collect(Collectors.toList()))
                    .orElse(Collections.emptyList());
            }
            else {
                throw e;
            }
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
    }

    protected Map<String, MatchDocs<SimpleDoc>> getJimRowResult(String[] r) {
        logSearchKey(r);
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(RecallMonitorUtils.getEnvUmpKey(getJimResultUmpKey),
                ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            if (basicInvokeParam.cache()) {
                CommonCacheWrapper<String, MatchDocs<SimpleDoc>> cache = CommonCacheFactory.getInstance()
                    .getCache(basicInvokeParam.cacheConfig());
                if (null == cache) {
                    LogUtil.info("query keys count:{}", r.length);
                    return getMatchDocs(r);
                }
                else {
                    List<String> keys = Arrays.asList(r);
                    List<Integer> reqCacheStats = new ArrayList<>();
                    reqCacheStats.add(keys.size());
                    List<String> noCacheKeysWrapper = new ArrayList<>();
                    Map<String, MatchDocs<SimpleDoc>> valueMap = cache.getAll(keys, nokeys -> {
                        List<String> currentNoCacheKeys = Lists.newArrayList(nokeys);
                        if (TraceUtils.isTraceDebug()) {
                            noCacheKeysWrapper.addAll(currentNoCacheKeys);
                        }
                        String[] arr = currentNoCacheKeys.toArray(new String[0]);
                        reqCacheStats.add(nokeys.size());
                        Map<String, MatchDocs<SimpleDoc>> rows = getMatchDocs(arr);
                        return currentNoCacheKeys.stream()
                            .filter(rows::containsKey)
                            .collect(Collectors.toMap(x -> x, rows::get));
                    });
                    if (TraceUtils.isTraceDebug()) {
                        List<String> cacheKeysWrapper = Arrays.asList(r);
                        LogUtil.info("cached key count:%s",
                                cacheKeysWrapper.stream().filter(x -> !noCacheKeysWrapper.contains(x)).count());
                        LogUtil.info("query key count:%s", noCacheKeysWrapper.size());
                    }
                    reqCacheStats.add(Math.toIntExact(cache.estimatedSize()));
                    MonitorUtils.reportCacheHit(reqCacheStats, cacheHitUmpKey, cacheSizeUmpKey);
                    return valueMap;
                }
            }
            else {
                LogUtil.info("query key count:{}", r.length);
                return getMatchDocs(r);
            }
        }
        catch (Exception e) {
            String requestId = ContextUtils.getRequestId();
            LogUtil.warn("{} get jim result error {}", requestId, ContextUtils.getNodeId(), e);
            if (TraceUtils.isTraceDebug()) {
                TraceUtils.addTraceLog("get jim result error, {}", e.toString());
            }
            MertricProvider.faultWatcher(watcher);
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
        return Maps.newHashMap();
    }

    protected MatchDocs<SimpleDoc> getJimResult(String[] r) {
        return formatJimResult(r, getJimRowResult(r));
    }

    private MatchDocs<SimpleDoc> formatJimResult(String[] jimKeys, Map<String, MatchDocs<SimpleDoc>> data) {
        // value与key顺序保持一致
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("{} query keys count:{}", dataSource, jimKeys.length);
            if (jimKeys.length > 0) {
                TraceUtils.addTraceLog("{}",
                        ObjectMapperUtils.convertObj(Arrays.asList(jimKeys).subList(0, Math.min(jimKeys.length, 5))));
            }
        }
        return MatchDocs.toMatchDocs(Arrays.stream(jimKeys)
            .flatMap(x -> data.getOrDefault(x, MatchDocs.EMPTY_DOCS).getData().stream())
            .collect(Collectors.toList()));
    }

    @Override
    public Opt16<MatchDocs<SimpleDoc>> responseParse(Opt16<MatchDocs<SimpleDoc>> values) {
        MonitorUtils.reportJimResponseCount(values, responseCountUmpKey);
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(responseProcessUmpKey), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            return responseProcess(values);
        }
        catch (Exception e) {
            String requestId = ContextUtils.getRequestId();
            LogUtil.error("{} {} response process failed", requestId, ContextUtils.getNodeId(), e);
            MertricProvider.faultWatcher(watcher);
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
        return Opt16.ofNullable(MatchDocs.EMPTY_DOCS);
    }

    protected Opt16<MatchDocs<SimpleDoc>> responseProcess(Opt16<MatchDocs<SimpleDoc>> data) {
        return data;
    }

    protected Map<String, MatchDocs<SimpleDoc>> getMatchDocs(String[] queryKeys) {
        if (basicInvokeParam.recallConfig().getJimValueType() != null) {
            if (basicInvokeParam.recallConfig().getJimValueType() == JimValueType.STR) {
                return getStrTypedSourceMatchDocs(queryKeys);
            }
            else if (basicInvokeParam.recallConfig().getJimValueType() == JimValueType.HASH) {
                return getHashTypedSourceMatchDocs(queryKeys);
            }
            else if (basicInvokeParam.recallConfig().getJimValueType() == JimValueType.ZSET) {
                return getZSetTypedSourceMatchDocs(queryKeys);
            }
            else {
                return getStrTypedSourceMatchDocs(queryKeys);
            }
        }
        else {
            return getStrTypedSourceMatchDocs(queryKeys);
        }
    }

    protected List<String> getStrValues(String[] queryKeys) {
        return mGet(queryKeys);
    }

    protected Map<String, MatchDocs<SimpleDoc>> getStrTypedSourceMatchDocs(String[] queryKeys) {
        List<String> valueList = getStrValues(queryKeys);
        if (valueList == null) {
            return Maps.newHashMap();
        }

        int size = Math.min(valueList.size(), queryKeys.length);
        Map<String, MatchDocs<SimpleDoc>> rows = new HashMap<>(size);
        Set<String> dupSet = new HashSet<>();
        int expectedRowCount = 0;
        for (int i = 0; i < size; i++) {
            String str = valueList.get(i);
            if (Objects.nonNull(str)) {
                MatchDocs<SimpleDoc> temp = parseOneJimValue(str, type, queryKeys[i], mergeSource(queryKeys[i], i),
                        dupSet, expectedRowCount);
                expectedRowCount = temp.size();
                rows.put(queryKeys[i], temp);
            }
        }
        return rows;
    }

    protected Map<String, MatchDocs<SimpleDoc>> getHashTypedSourceMatchDocs(String[] queryKeys) {
        if (queryKeys == null) {
            return Maps.newHashMap();
        }
        Map<String, MatchDocs<SimpleDoc>> rows = new HashMap<>(queryKeys.length);
        Map<String, Map<String, String>> values = mHashGet(queryKeys);
        for (int i = 0; i < queryKeys.length; i++) {
            if (!values.containsKey(queryKeys[i])) {
                continue;
            }
            for (Map.Entry<String, String> entry : values.get(queryKeys[i]).entrySet()) {
                MatchDocs<SimpleDoc> temp = parseOneJimValue(entry.getValue(), type, queryKeys[i],
                        mergeSource(queryKeys[i], i), null, 1);
                rows.put(queryKeys[i], temp);
            }
        }
        return rows;
    }

    Map<String, Map<String, String>> getHashValues(String[] queryKeys) {
        return mHashGet(queryKeys);
    }

    private Map<String, Map<String, String>> mHashGet(String[] r) {
        if (r == null || r.length == 0) {
            return Collections.emptyMap();
        }
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(RecallMonitorUtils.getEnvUmpKey(jimdbRequestUmpKey),
                ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()),
                MetricTag.of("dataSource", dataSource));
        Map<String, Map<String, String>> result = new HashMap<>(r.length);
        try {
            Callable<Void> task = () -> {
                for (String key : r) {
                    Map<String, String> value = getService().hGetAll(key);
                    if (value != null && !value.isEmpty()) {
                        result.put(key, value);
                    }
                }
                return null;
            };
            Future<Void> future = jimDBExecutor.submit(task);
            future.get(timeout, MILLISECONDS);
            return result;
        }
        catch (TimeoutException e) {
            LogUtil.warn("read jimdb {} timeout", dataSource);
            MertricProvider.faultWatcher(watcher);
            return result;
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LogUtil.warn("read jimdb {} interrupted", dataSource);
            return result;
        }
        catch (ExecutionException e) {
            MertricProvider.faultWatcher(watcher);
            Throwable cause = e.getCause();
            if (cause instanceof JimException && (cause.toString().toLowerCase().contains("timeout")
                    || cause.toString().toLowerCase().contains("interrupted"))) {
                LogUtil.warn("read jimdb {} timeout", dataSource);
                return result;
            }
            throw new RuntimeException(cause);
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
    }

    protected Map<String, MatchDocs<SimpleDoc>> getZSetTypedSourceMatchDocs(String[] queryKeys) {
        throw new RuntimeException("not implemented");
    }

    protected Map<String, Object> mergeSource(String jimKey, int idx) {
        Map<String, Object> tempRowSource = null;
        if (basicInvokeParam.keySourceMap() != null) {
            tempRowSource = basicInvokeParam.keySourceMap().get(jimKey);
        }

        Map<String, Object> sourceValue;
        if (tempRowSource != null) {
            sourceValue = new HashMap<>(tempRowSource);
        }
        else if (CollectionUtils.isNotEmpty(basicInvokeParam.rowSource())
                && idx < basicInvokeParam.rowSource().size()) {
            sourceValue = new HashMap<>(basicInvokeParam.rowSource().get(idx));
        }
        else {
            sourceValue = new HashMap<>();
        }

        if (!basicInvokeParam.source().isEmpty()) {
            basicInvokeParam.source().forEach((k, v) -> sourceValue.computeIfAbsent(k, k1 -> v));
        }
        return sourceValue;
    }

    protected MatchDocs<SimpleDoc> parseOneJimValue(String str, Type type, String jimKey, Map<String, Object> source,
            Set<String> dupSet, int expectedRowCount) {
        try {
            JimDBValuePatternFormat format = basicInvokeParam.valuePatternFormat();
            if (format == null) {
                return MatchDocs.convertFromDataSet(
                        CommonMethods.parseStrByPattern(basicInvokeParam.valueReplace(), str, type),
                        SimpleDoc::convertFromRow);
            }
            if (str == null || str.isEmpty()) {
                return MatchDocs.EMPTY_DOCS;
            }
            if (format.getRowSep() == null) {
                SimpleDoc doc = parseOneStrRow(str, format, type, jimKey, source, dupSet);
                if (doc == null) {
                    return MatchDocs.EMPTY_DOCS;
                }
                return MatchDocs.toMatchDocs(Collections.singletonList(doc));
            }

            List<String> rows = StrUtils.splitByStr(str, format.getRowSep(), expectedRowCount);
            List<SimpleDoc> data = new ArrayList<>(rows.size());
            for (String row : rows) {
                SimpleDoc doc = parseOneStrRow(row, format, type, jimKey, source, dupSet);
                if (doc != null) {
                    data.add(doc);
                }
            }
            return MatchDocs.toMatchDocs(data);
        }
        catch (Exception e) {
            LogUtil.error("parse jim value error, {}, {}", str, jimKey);
            if (TraceUtils.isTraceDebug()) {
                TraceUtils.addTraceLog("parse jim value error %s, %s, %s, %s", e.getMessage(), ContextUtils.getNodeId(),
                        str, jimKey);
            }
            throw e;
        }
    }

    protected SimpleDoc parseOneStrRow(String str, JimDBValuePatternFormat format, Type type, String jimKey,
            Map<String, Object> source, Set<String> dupSet) {
        try {
            String fieldStr;
            SimpleDoc r = new SimpleDoc();
            r.setFieldValue(brJimKey, jimKey);
            r.setFieldValue(brSourceValue, source);

            if (format.getIdSep() != null && format.getIdName() != null) {
                String idSep = format.getIdSep();
                int sepIdx = str.indexOf(idSep);
                String id;
                if (sepIdx == -1) {
                    id = str;
                    fieldStr = null;
                }
                else {
                    id = str.substring(0, sepIdx);
                    fieldStr = str.substring(sepIdx + idSep.length());
                }
                if (id.isEmpty() || (dupSet != null && !dupSet.add(id))) {
                    return null;
                }
                r.setFieldValue(format.getIdName(), id);
                r.setId(id);
                if (fieldStr == null) {
                    r.setType(type.getValue());
                    return r;
                }
            }
            else {
                fieldStr = str;
            }
            List<String> fieldValues = StrUtils.splitByStr(fieldStr, format.getFieldSep());
            if (fieldValues.size() < format.getFieldColumns().size()) {
                if (!basicInvokeParam.recallConfig().isIgnoreFormatMissingValue()) {
                    LogUtil.warn("fieldValues:{} format wrong, fieldSep:{}, require fields:{}", fieldStr,
                            format.getFieldSep(), format.getFieldColumns());
                    return null;
                }
                else {
                    LogUtil.warn("fieldValues:{} format wrong, continue, fieldSep:{}, require fields:{}", fieldValues,
                            format.getFieldSep(), format.getFieldColumns());
                }
            }
            int fieldCount = Math.min(fieldValues.size(), format.getFieldColumns().size());
            for (int i = 0; i < fieldCount; i++) {
                String column = format.getFieldColumns().get(i);
                String value = fieldValues.get(i);

                if (value != null && !value.isEmpty()) {
                    char first = value.charAt(0);
                    char last = value.charAt(value.length() - 1);
                    if (first <= ' ' || last <= ' ') {
                        value = value.trim();
                    }
                }

                BasicRecallFieldNameEnums fieldName = BasicRecallFieldNameEnums.getFieldName(column);
                if (fieldName == brItemId) {
                    if (dupSet != null && !dupSet.add(value)) {
                        return null;
                    }
                    r.setId(value);
                }
                if (fieldName != null && fieldName.getFieldType() == FieldType.ARRAY) {
                    if (value != null) {
                        String[] arr = value.split("\u001d");
                        r.setFieldValue(column, arr);
                    }
                    else {
                        r.setFieldValue(column, fieldName.getDefaultValue());
                    }
                }
                else {
                    r.setFieldValue(column, value);
                }
            }
            r.setType(Objects.requireNonNullElse(r.getFieldValue(brValueType), type.getValue()));
            return r;
        }
        catch (Exception e) {
            LogUtil.warn("parse str error, {}, {}", str, jimKey, e);
            return null;
        }
    }

    protected String getRecallPoolId(Map<String, Object> source, Map<String, Object> rowSource) {
        String poolIdKey = Opt16.ofNullable(basicInvokeParam.poolIdKey()).orElse(ConstantsConfig.POOL_ID);
        if (rowSource != null && rowSource.containsKey(poolIdKey)) {
            return (String) rowSource.get(poolIdKey);
        }
        if (source != null && source.containsKey(poolIdKey)) {
            return (String) source.get(poolIdKey);
        }
        return null;
    }

    /*
     * return true if duplicate else false
     */
    protected boolean convertFromRow(SimpleDoc localDoc, String jimKey, double baseScore, int tempIdx,
            Set<String> dupKeySet, List<BasicRecallItem> result) {
        return false;
    }

    private Map<String, MatchDocs<SimpleDoc>> safeGetFuture(Future<Map<String, MatchDocs<SimpleDoc>>> future,
            String[] keys) {
        String errorMsg;
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(jimdbBatchRequestUmpKey), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            return future.get();
        }
        catch (CancellationException e) {
            LogUtil.warn("{} {} task cancelled: {}", ContextUtils.getNodeId(), ContextUtils.getGraphId(), future);
            errorMsg = e.toString();
            MertricProvider.faultWatcher(watcher);
        }
        catch (ExecutionException e) {
            LogUtil.warn("{} {} execution failed: {}", ContextUtils.getNodeId(), ContextUtils.getGraphId(), future, e);
            errorMsg = e.toString();
            MertricProvider.faultWatcher(watcher);
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LogUtil.warn("{} {} execution interrupted: {}", ContextUtils.getNodeId(), ContextUtils.getGraphId(), future,
                    e);
            errorMsg = e.toString();
            MertricProvider.faultWatcher(watcher);
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("batch task error:%s %s", errorMsg, Arrays.asList(keys));
        }
        return Stream.of(keys).collect(Collectors.toMap(Function.identity(), x -> MatchDocs.EMPTY_DOCS));
    }

    protected SimpleDoc convertItemToLocalDoc(BasicRecallItem recallItem) {
        SimpleDoc doc = new SimpleDoc();
        doc.setFieldValue(brBasicRecallItem, recallItem);
        return doc;
    }

    protected SimpleDoc convertItemToLocalDoc(TriggerItem item) {
        SimpleDoc r = new SimpleDoc();
        r.setFieldValue(brTriggerItem, item);
        return r;
    }

    protected <T> List<T> dupJimDBItems(List<SimpleDoc> itemList, BasicRecallFieldNameEnums fieldName) {
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(dupJimResultPhaseSecondUmpKey), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            List<T> typedItems = itemList.stream().map(x -> x.<T>getFieldValue(fieldName)).collect(Collectors.toList());
            List<T> items = typedItems.stream().map(x -> (T) x).collect(Collectors.toList());
            Map<String, Integer> itemKeyMap = new HashMap<>(items.size());
            int dupCount = 0;
            List<T> newItems = new ArrayList<>(itemList.size());
            for (T item : items) {
                String itemKey = getInnerItemKey(item);
                Integer idx = itemKeyMap.get(itemKey);
                if (idx != null) {
                    double currentScore = getInnerItemScore(item);
                    T existingItem = newItems.get(idx);
                    if (currentScore > getInnerItemScore(existingItem)) {
                        newItems.set(idx, item);
                    }
                    dupCount++;
                }
                else {
                    newItems.add(item);
                    itemKeyMap.put(itemKey, newItems.size() - 1);
                }
            }
            if (TraceUtils.isTraceDebug()) {
                TraceUtils.addTraceLog("recall result itemKey dup phase 2 count:%s", dupCount);
            }
            MonitorUtils.reportCommonCountMonitor(dupCount, dupJimResultCountPhaseSecondUmpKey);
            return newItems;
        }
        catch (Exception e) {
            MertricProvider.faultWatcher(watcher);
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
        return Collections.emptyList();
    }

    private <T> String getInnerItemKey(T item) {
        if (item.getClass().isAssignableFrom(TriggerItem.class)) {
            return ((TriggerItem) item).triggerKey();
        }
        else if (item.getClass().isAssignableFrom(BasicRecallItem.class)) {
            return ((BasicRecallItem) item).recallItemKey();
        }
        else {
            throw new RuntimeException("not support type " + item.getClass().getSimpleName());
        }
    }

    private <T> Double getInnerItemScore(T item) {
        if (item.getClass().isAssignableFrom(TriggerItem.class)) {
            return ((TriggerItem) item).triggerScore();
        }
        else if (item.getClass().isAssignableFrom(BasicRecallItem.class)) {
            return ((BasicRecallItem) item).matchScore();
        }
        else {
            throw new RuntimeException("not support type " + item.getClass().getSimpleName());
        }
    }

    private void logSearchKey(String... value) {
        if (logSearchKey) {
            PVLogInfoUtils.log(ContextUtils.getNodeId() + " jimKey", value);
        }

    }

    public void setLogSearchKey(ProcessorType type) {
        logSearchKey = type == ProcessorType.CONTEXT;
    }

    public String getPoolIdFromRow(SimpleDoc doc) {
        return doc.getFieldValue(brPoolId);
    }

}
