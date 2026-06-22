package com.jd.gie.content.recall.basic.operator.third.rag;

import cn.hutool.core.collection.CollectionUtil;
import com.google.common.base.Joiner;
import com.google.common.collect.Maps;
import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.model.EmbRecallConfig;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.TianjiRecallConfig;
import com.jd.gie.content.recall.basic.model.data.FilterOperationConfig;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.SimpleHttpRecallInvoker;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RequestUtils;
import com.jd.gie.content.recall.basic.operator.utils.http.HttpResponse;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.config.context.ContextHolder;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.ThreadUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
public class TianjiEmbRecallInvoker extends SimpleHttpRecallInvoker {

    static final String ASSEMBLY_QUERIES = "assemblyQueries";

    static final String TOP_N = "topN";

    private static final Joiner FILTERS_JOINER = Joiner.on(" AND ");

    private static final int DEFAULT_PARALLELISM_LIMIT = 4;

    private static final int DEFAULT_OVERALL_TIMEOUT_MS = 1000;

    private static final ExecutorService TIANJI_EXECUTOR = ThreadUtils.ioExecutorService(40, 160,
            new ArrayBlockingQueue<>(1024), "tianjiEmbRecallExecutor");

    /**
     * 注入的查询向量。如果不为空，buildAssemblyQueries 优先使用此向量， 否则从 processContext 中通过
     * queryVecParamName 读取。
     */
    private List<Float> queryVec;

    public TianjiEmbRecallInvoker() {
    }

    public TianjiEmbRecallInvoker(String dataSource, BasicRecallInvokeParam invokeParam) {
        super(dataSource, invokeParam);
    }

    public void setQueryVec(List<Float> queryVec) {
        this.queryVec = queryVec;
    }

    @Override
    public Map<String, Object> requestParse() {
        TianjiRecallConfig recallConfig = (TianjiRecallConfig) basicInvokeParam.recallConfig();
        BuildResult buildResult = buildAssemblyQueries(recallConfig, basicInvokeParam.processContext());
        Map<String, Object> requestParams = Maps.newHashMap();
        requestParams.put(ASSEMBLY_QUERIES, buildResult.assemblyQueries);
        requestParams.put(TOP_N, buildResult.topN);
        return requestParams;
    }

    BuildResult buildAssemblyQueries(TianjiRecallConfig recallConfig, ProcessContext processContext) {
        if (recallConfig == null) {
            LogUtil.error("tianji recall config is null");
            return BuildResult.empty();
        }
        String assemblyQuery = recallConfig.getAssemblyQuery();
        if (StringUtils.isBlank(assemblyQuery)) {
            LogUtil.error("tianji assemblyQuery is empty");
            return BuildResult.empty();
        }

        // 优先使用注入的 queryVec，否则从 processContext 读取
        Object queryVecValue = this.queryVec;
        if (queryVecValue == null) {
            if (StringUtils.isBlank(recallConfig.getQueryVecParamName())) {
                LogUtil.error("tianji queryVecParamName is empty and no injected queryVec");
                return BuildResult.empty();
            }
            queryVecValue = getProcessContextValue(processContext, recallConfig.getQueryVecParamName()).orElse(null);
        }
        if (queryVecValue == null) {
            LogUtil.error("tianji request query vec empty");
            return BuildResult.empty();
        }

        int topN = resolveTopN(recallConfig, processContext);
        if (topN <= 0) {
            LogUtil.error("tianji topN must be greater than 0, topN={}", topN);
            return BuildResult.empty();
        }

        List<String> queryVecSegments = splitQueryVec(queryVecValue, recallConfig.getEmbeddingDim(),
                recallConfig.isNeedNormVec());
        if (queryVecSegments.isEmpty()) {
            return BuildResult.empty();
        }

        List<String> filters = buildFilterQuery(recallConfig, processContext);
        List<String> assemblyQueries = new ArrayList<>(queryVecSegments.size());
        for (String queryVecSegment : queryVecSegments) {
            String finalQuery = assemblyQuery.replace("{queryVec}", queryVecSegment)
                .replace("{topN}", String.valueOf(topN));
            if (CollectionUtil.isNotEmpty(filters)) {
                finalQuery = finalQuery + " AND " + FILTERS_JOINER.join(filters);
            }
            finalQuery = QrsSearchSqlHelper.appendKvPairs(finalQuery, buildSqlKvPairs(finalQuery, recallConfig));
            assemblyQueries.add(finalQuery);
        }
        LogUtil.info("tianji assembly query count={}, firstQuery={}", assemblyQueries.size(),
                QrsSearchSqlHelper.truncate(assemblyQueries.get(0)));
        return new BuildResult(assemblyQueries, topN);
    }

    private Map<String, String> buildSqlKvPairs(String finalQuery, TianjiRecallConfig recallConfig) {
        Map<String, String> kvPairs = recallConfig.getKvPairs();
        Integer sqlTimeout = resolveSqlTimeout(finalQuery, recallConfig);
        if (sqlTimeout == null || sqlTimeout <= 0) {
            return kvPairs;
        }
        Map<String, String> mergedKvPairs = new LinkedHashMap<>();
        if (kvPairs != null) {
            mergedKvPairs.putAll(kvPairs);
        }
        mergedKvPairs.put("timeout", String.valueOf(sqlTimeout));
        return mergedKvPairs;
    }

    private Integer resolveSqlTimeout(String finalQuery, TianjiRecallConfig recallConfig) {
        if (finalQuery != null && finalQuery.contains("&&kvpair=") && finalQuery.contains("timeout:")) {
            return null;
        }
        if (recallConfig.getSqlTimeout() != null && recallConfig.getSqlTimeout() > 0) {
            return recallConfig.getSqlTimeout();
        }
        Map<String, String> kvPairs = recallConfig.getKvPairs();
        if (kvPairs != null && kvPairs.containsKey("timeout")) {
            return null;
        }
        return recallConfig.getTimeout();
    }

    private int resolveTopN(TianjiRecallConfig recallConfig, ProcessContext processContext) {
        if (recallConfig.getTopNParamName() == null) {
            return recallConfig.getTopN();
        }
        Object tempVal = getProcessContextValue(processContext, recallConfig.getTopNParamName()).orElse(null);
        if (tempVal == null) {
            return recallConfig.getTopN();
        }
        try {
            return NumberUtils.parseNumber(tempVal.toString(), Integer.class);
        }
        catch (Exception e) {
            LogUtil.warn("tianji request topN format wrong {}, use config topN={}", tempVal, recallConfig.getTopN());
            return recallConfig.getTopN();
        }
    }

    private String normVec(List<String> segment) {
        if (segment == null || segment.isEmpty()) {
            LogUtil.warn("tianji normVec: empty segment");
            return "";
        }

        // 转换为 double 数组
        double[] vector = new double[segment.size()];
        for (int i = 0; i < segment.size(); i++) {
            try {
                vector[i] = Double.parseDouble(segment.get(i).trim());
            }
            catch (NumberFormatException e) {
                LogUtil.warn("tianji normVec: invalid number format '{}', treating as 0.0", segment.get(i));
                vector[i] = 0.0;
            }
        }

        // 计算 L2 范数
        double norm = 0.0;
        for (double v : vector) {
            norm += v * v;
        }
        norm = Math.sqrt(norm);

        // 避免除以零
        if (norm == 0.0) {
            LogUtil.warn("tianji normVec: zero vector, returning original");
            return Joiner.on(",").join(segment);
        }

        // 归一化并格式化结果
        List<String> normalized = new ArrayList<>(vector.length);
        for (double v : vector) {
            normalized.add(String.valueOf(v / norm));
        }

        return Joiner.on(",").join(normalized);
    }

    List<String> splitQueryVec(Object queryVec, int embeddingDim, boolean needNorm) {
        List<String> dimensions = toQueryVecDimensions(queryVec);
        if (dimensions.isEmpty()) {
            LogUtil.error("tianji query vec has no valid dimensions");
            return java.util.Collections.emptyList();
        }
        if (embeddingDim <= 0 || dimensions.size() <= embeddingDim) {
            LogUtil.info("tianji query vec dim {} not greater than embeddingDim {}, no split", dimensions.size(),
                    embeddingDim);
            return java.util.Collections.singletonList(Joiner.on(",").join(dimensions));
        }
        if (dimensions.size() % embeddingDim != 0) {
            LogUtil.error("tianji query vec dimension mismatch, vecDim={}, embeddingDim={}", dimensions.size(),
                    embeddingDim);
            return java.util.Collections.emptyList();
        }
        List<String> segments = new ArrayList<>(dimensions.size() / embeddingDim);
        for (int start = 0; start < dimensions.size(); start += embeddingDim) {
            List<String> segment = dimensions.subList(start, start + embeddingDim);
            if (needNorm) {
                segments.add(normVec(segment));
            }
            else {
                segments.add(Joiner.on(",").join(segment));
            }
        }
        return segments;
    }

    private List<String> toQueryVecDimensions(Object queryVec) {
        if (queryVec == null) {
            return java.util.Collections.emptyList();
        }
        if (queryVec instanceof Collection) {
            return ((Collection<?>) queryVec).stream()
                .filter(Objects::nonNull)
                .map(Object::toString)
                .map(String::trim)
                .filter(StringUtils::isNotEmpty)
                .collect(Collectors.toList());
        }
        Class<?> queryVecClass = queryVec.getClass();
        if (queryVecClass.isArray()) {
            int length = Array.getLength(queryVec);
            List<String> dimensions = new ArrayList<>(length);
            for (int i = 0; i < length; i++) {
                Object value = Array.get(queryVec, i);
                if (value != null && StringUtils.isNotEmpty(value.toString().trim())) {
                    dimensions.add(value.toString().trim());
                }
            }
            return dimensions;
        }
        return java.util.Arrays.stream(queryVec.toString().split(","))
            .map(String::trim)
            .filter(StringUtils::isNotEmpty)
            .collect(Collectors.toList());
    }

    private List<String> buildFilterQuery(TianjiRecallConfig recallConfig, ProcessContext processContext) {
        List<String> filters = new ArrayList<>();
        if (CollectionUtil.isNotEmpty(recallConfig.getReqFilters())) {
            for (FilterOperationConfig filterConfig : recallConfig.getReqFilters()) {
                if (filterConfig == null || filterConfig.getValue() == null) {
                    continue;
                }
                Object reqValue = getProcessContextValue(processContext, filterConfig.getValue().toString())
                    .orElse(null);
                if (reqValue != null) {
                    filters.add(buildFilterExpression(filterConfig, reqValue));
                }
            }
        }
        if (CollectionUtil.isNotEmpty(recallConfig.getDefaultFilters())) {
            for (FilterOperationConfig filterConfig : recallConfig.getDefaultFilters()) {
                if (filterConfig != null && filterConfig.getValue() != null) {
                    filters.add(buildFilterExpression(filterConfig, filterConfig.getValue()));
                }
            }
        }
        return filters;
    }

    private java.util.Optional<Object> getProcessContextValue(ProcessContext processContext, String key) {
        if (processContext == null || StringUtils.isBlank(key)) {
            return java.util.Optional.empty();
        }
        try {
            Object value = RequestUtils.getProcessContextValue(processContext, key).orElse(null);
            if (value != null) {
                return java.util.Optional.of(value);
            }
        }
        catch (Exception e) {
            LogUtil.warn("tianji get process context value failed, key={}, error={}", key, e.toString());
        }
        try {
            Map<String, ContextHolder<Object>> contextData = processContext.getContextData();
            if (contextData == null) {
                return java.util.Optional.empty();
            }
            ContextHolder<Object> holder = contextData.get(key);
            return holder == null ? java.util.Optional.empty() : java.util.Optional.ofNullable(holder.getValue());
        }
        catch (Exception e) {
            LogUtil.warn("tianji get fallback context value failed, key={}, error={}", key, e.toString());
            return java.util.Optional.empty();
        }
    }

    private String buildFilterExpression(FilterOperationConfig filterConfig, Object value) {
        String symbol = filterConfig.getOperation().getSymbol();
        String formattedValue = formatSqlValue(value);
        if (StringUtils.isAlpha(symbol)) {
            return filterConfig.getField() + " " + symbol + " " + formattedValue;
        }
        return filterConfig.getField() + symbol + formattedValue;
    }

    private String formatSqlValue(Object value) {
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        if (value instanceof Collection) {
            Collection<?> values = (Collection<?>) value;
            return values.stream().map(this::formatSqlValue).collect(Collectors.joining(",", "(", ")"));
        }
        String text = String.valueOf(value);
        if (StringUtils.isBlank(text)) {
            return "''";
        }
        if (isRawSqlValue(text)) {
            return text;
        }
        return "'" + text.replace("'", "\\'") + "'";
    }

    private boolean isRawSqlValue(String value) {
        String text = value.trim();
        return StringUtils.isNumeric(text) || text.matches("-?\\d+(\\.\\d+)?") || text.startsWith("'")
                || text.startsWith("\"") || text.startsWith("(");
    }

    @Override
    protected MatchDocs<SimpleDoc> getHttpRecallResult(Map<String, Object> param) {
        List<String> assemblyQueries = (List<String>) param.get(ASSEMBLY_QUERIES);
        Integer topN = (Integer) param.get(TOP_N);
        if (CollectionUtil.isEmpty(assemblyQueries) || topN == null || topN <= 0) {
            return MatchDocs.EMPTY_DOCS;
        }
        TianjiRecallConfig recallConfig = (TianjiRecallConfig) basicInvokeParam.recallConfig();
        if (assemblyQueries.size() == 1) {
            MatchDocs<SimpleDoc> result = invokeSingleQuery(assemblyQueries.get(0), recallConfig);
            return mergeAndLimit(java.util.Collections.singletonList(result), topN);
        }
        long waitTimeout = this.timeout > 0 ? this.timeout : DEFAULT_OVERALL_TIMEOUT_MS;
        List<MatchDocs<SimpleDoc>> shardResults = new ArrayList<>(assemblyQueries.size());
        int parallelism = resolveParallelism(recallConfig, assemblyQueries.size());

        int totalShards = assemblyQueries.size();
        int successCount = 0;
        int failedCount = 0;
        int timeoutCount = 0;

        for (int start = 0; start < assemblyQueries.size(); start += parallelism) {
            int end = Math.min(start + parallelism, assemblyQueries.size());
            List<CompletableFuture<MatchDocs<SimpleDoc>>> futures = new ArrayList<>(end - start);
            for (String assemblyQuery : assemblyQueries.subList(start, end)) {
                futures.add(CompletableFuture.supplyAsync(() -> invokeSingleQuery(assemblyQuery, recallConfig),
                        TIANJI_EXECUTOR));
            }
            try {
                CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                    .get(waitTimeout, TimeUnit.MILLISECONDS);
            }
            catch (Exception e) {
                LogUtil.warn("tianji shard recall window failed or timeout", e);
            }
            for (CompletableFuture<MatchDocs<SimpleDoc>> future : futures) {
                if (!future.isDone()) {
                    future.cancel(true);
                    timeoutCount++;
                    continue;
                }
                if (future.isCompletedExceptionally()) {
                    failedCount++;
                    continue;
                }
                MatchDocs<SimpleDoc> result = future.getNow(null);
                if (result != null && result.size() > 0) {
                    shardResults.add(result);
                    successCount++;
                }
                else {
                    successCount++;
                }
            }
        }

        LogUtil.info(
                "tianji parallel recall stats, totalShards={}, success={}, failed={}, timeout={}, "
                        + "validResults={}, parallelism={}, timeoutMs={}",
                totalShards, successCount, failedCount, timeoutCount, shardResults.size(), parallelism, waitTimeout);

        return mergeAndLimit(shardResults, topN);
    }

    private int resolveParallelism(TianjiRecallConfig recallConfig, int shardCount) {
        if (shardCount <= 1) {
            return 1;
        }
        int configured = recallConfig.getParallelism();
        if (configured > 0) {
            return Math.min(configured, shardCount);
        }
        return Math.min(DEFAULT_PARALLELISM_LIMIT, shardCount);
    }

    private MatchDocs<SimpleDoc> invokeSingleQuery(String assemblyQuery, TianjiRecallConfig recallConfig) {
        try {
            HttpResponse response = QrsSearchSqlHelper.postSearchSql(assemblyQuery, this.timeout,
                    DEFAULT_OVERALL_TIMEOUT_MS, 200);
            if (response == null) {
                return MatchDocs.EMPTY_DOCS;
            }
            return parseResponse(response.getBody());
        }
        catch (Exception e) {
            LogUtil.error("tianji HTTP recall request failed", e);
            return MatchDocs.EMPTY_DOCS;
        }
    }

    MatchDocs<SimpleDoc> parseResponse(String response) {
        return QrsSearchSqlHelper.parseSqlResultResponse(response, basicInvokeParam);
    }

    MatchDocs<SimpleDoc> mergeAndLimit(List<MatchDocs<SimpleDoc>> shardResults, int topN) {
        if (CollectionUtil.isEmpty(shardResults)) {
            return MatchDocs.EMPTY_DOCS;
        }
        TianjiRecallConfig recallConfig = (TianjiRecallConfig) basicInvokeParam.recallConfig();
        String mergeMode = recallConfig != null ? recallConfig.getMergeMode() : TianjiRecallConfig.MERGE_MODE_GLOBAL;
        if (TianjiRecallConfig.MERGE_MODE_QUOTA.equals(mergeMode)) {
            return mergeByQuota(shardResults, topN);
        }
        return mergeByGlobal(shardResults, topN);
    }

    /**
     * 分片公平配额合并：每路召回结果按配额取 topN / shardCount，然后合并 后续路的结果需与已加入的最终结果做 ID 去重
     */
    private MatchDocs<SimpleDoc> mergeByQuota(List<MatchDocs<SimpleDoc>> shardResults, int topN) {
        int shardCount = shardResults.size();
        int quotaPerShard = topN / shardCount;
        int remainder = topN % shardCount;
        List<SimpleDoc> merged = new ArrayList<>(topN);
        Set<String> seenIds = new HashSet<>();
        int noIdIndex = 0;

        for (int i = 0; i < shardCount; i++) {
            MatchDocs<SimpleDoc> matchDocs = shardResults.get(i);
            if (matchDocs == null || CollectionUtil.isEmpty(matchDocs.getData())) {
                continue;
            }
            int limit = Math.min(quotaPerShard + (i < remainder ? 1 : 0), matchDocs.getData().size());
            for (int j = 0; j < limit; j++) {
                SimpleDoc doc = matchDocs.getData().get(j);
                BasicRecallItem item = doc.getFieldValue(BasicRecallFieldNameEnums.brBasicRecallItem);
                if (item == null) {
                    continue;
                }
                String itemId = item.recallItemId();
                String key = StringUtils.isBlank(itemId) ? "__NO_ID__" + noIdIndex++ : itemId;
                if (!seenIds.contains(key)) {
                    seenIds.add(key);
                    merged.add(doc);
                }
            }
        }

        LogUtil.info("tianji merge by quota, shardCount={}, quotaPerShard={}, remainder={}, total={}, deduped={}",
                shardCount, quotaPerShard, remainder, merged.size(),
                shardResults.stream().mapToInt(d -> d == null ? 0 : d.getData().size()).sum());
        return new MatchDocs<>(merged);
    }

    /**
     * 全局合并：去重 + 排序 + topN
     */
    private MatchDocs<SimpleDoc> mergeByGlobal(List<MatchDocs<SimpleDoc>> shardResults, int topN) {
        Map<String, SimpleDoc> dedup = new LinkedHashMap<>();
        int noIdIndex = 0;
        for (MatchDocs<SimpleDoc> matchDocs : shardResults) {
            if (matchDocs == null || CollectionUtil.isEmpty(matchDocs.getData())) {
                continue;
            }
            for (SimpleDoc doc : matchDocs.getData()) {
                BasicRecallItem item = doc.getFieldValue(BasicRecallFieldNameEnums.brBasicRecallItem);
                if (item == null) {
                    continue;
                }
                String itemId = item.recallItemId();
                String key = StringUtils.isBlank(itemId) ? "__NO_ID__" + noIdIndex++ : itemId;
                SimpleDoc existing = dedup.get(key);
                if (existing == null || compareScore(doc, existing) > 0) {
                    dedup.put(key, doc);
                }
            }
        }
        if (dedup.isEmpty()) {
            return MatchDocs.EMPTY_DOCS;
        }
        List<SimpleDoc> merged = new ArrayList<>(dedup.values());
        merged.sort(Comparator.comparing(this::scoreForSort, Comparator.nullsLast(Comparator.reverseOrder())));
        if (topN > 0 && merged.size() > topN) {
            merged = new ArrayList<>(merged.subList(0, topN));
        }
        return new MatchDocs<>(merged);
    }

    private int compareScore(SimpleDoc left, SimpleDoc right) {
        Double leftScore = scoreForSort(left);
        Double rightScore = scoreForSort(right);
        if (leftScore == null && rightScore == null) {
            return 0;
        }
        if (leftScore == null) {
            return -1;
        }
        if (rightScore == null) {
            return 1;
        }
        return Double.compare(leftScore, rightScore);
    }

    private Double scoreForSort(SimpleDoc doc) {
        if (doc == null) {
            return null;
        }
        BasicRecallItem item = doc.getFieldValue(BasicRecallFieldNameEnums.brBasicRecallItem);
        return item != null ? item.matchScore() : doc.getScore();
    }

    static class BuildResult {

        private final List<String> assemblyQueries;

        private final int topN;

        BuildResult(List<String> assemblyQueries, int topN) {
            this.assemblyQueries = assemblyQueries;
            this.topN = topN;
        }

        static BuildResult empty() {
            return new BuildResult(java.util.Collections.emptyList(), 0);
        }

        List<String> getAssemblyQueries() {
            return assemblyQueries;
        }

        int getTopN() {
            return topN;
        }

    }

}
