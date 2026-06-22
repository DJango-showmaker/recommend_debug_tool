package com.jd.gie.content.recall.basic.operator.third.rag;

import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.model.CompareOperationEnum;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.TianjiRecallConfig;
import com.jd.gie.content.recall.basic.model.data.FilterOperationConfig;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.enums.Type;
import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class TianjiEmbRecallInvokerTest {

    @Test
    public void buildAssemblyQueriesShouldSplitVectorAndAppendFilters() {
        TianjiRecallConfig config = baseConfig();
        config.setEmbeddingDim(2);
        config.setTopNParamName("dynamicTopN");
        config.setReqFilters(Collections.singletonList(filter("cid3", CompareOperationEnum.EQUAL, "reqCid3")));
        config.setDefaultFilters(Collections.singletonList(filter("status", CompareOperationEnum.EQUAL, 1)));
        Map<String, String> kvPairs = new LinkedHashMap<>();
        kvPairs.put("databaseName", "db");
        kvPairs.put("formatType", "full_json");
        config.setKvPairs(kvPairs);

        ProcessContext context = ProcessContext.init();
        context.addContextData("queryVec", "1,2,3,4");
        context.addContextData("dynamicTopN", "5");
        context.addContextData("reqCid3", "123");

        TianjiEmbRecallInvoker.BuildResult result = invoker(config, context).buildAssemblyQueries(config, context);

        Assert.assertEquals(5, result.getTopN());
        Assert.assertEquals(2, result.getAssemblyQueries().size());
        Assert.assertEquals(
                "select sku_id as recallItemId, vector_score('embedding_index') as matchScore from t where MATCHINDEX('embedding_index', '1,2&n=5') AND cid3=123 AND status=1&&kvpair=databaseName:db;formatType:full_json",
                result.getAssemblyQueries().get(0));
        Assert.assertEquals(
                "select sku_id as recallItemId, vector_score('embedding_index') as matchScore from t where MATCHINDEX('embedding_index', '3,4&n=5') AND cid3=123 AND status=1&&kvpair=databaseName:db;formatType:full_json",
                result.getAssemblyQueries().get(1));
    }

    @Test
    public void buildAssemblyQueriesShouldSupportFloatListVector() {
        TianjiRecallConfig config = baseConfig();
        config.setEmbeddingDim(2);

        ProcessContext context = ProcessContext.init();
        context.addContextData("queryVec", Arrays.asList(0.1F, -0.2F, 0.3F, 0.4F));

        TianjiEmbRecallInvoker.BuildResult result = invoker(config, context).buildAssemblyQueries(config, context);

        Assert.assertEquals(10, result.getTopN());
        Assert.assertEquals(2, result.getAssemblyQueries().size());
        Assert.assertEquals(
                "select sku_id as recallItemId, vector_score('embedding_index') as matchScore from t where MATCHINDEX('embedding_index', '0.1,-0.2&n=10')",
                result.getAssemblyQueries().get(0));
        Assert.assertEquals(
                "select sku_id as recallItemId, vector_score('embedding_index') as matchScore from t where MATCHINDEX('embedding_index', '0.3,0.4&n=10')",
                result.getAssemblyQueries().get(1));
    }

    @Test
    public void buildAssemblyQueriesShouldAppendSqlTimeoutToKvPair() {
        TianjiRecallConfig config = baseConfig();
        config.setSqlTimeout(30);
        Map<String, String> kvPairs = new LinkedHashMap<>();
        kvPairs.put("databaseName", "db");
        kvPairs.put("formatType", "json");
        config.setKvPairs(kvPairs);

        ProcessContext context = ProcessContext.init();
        context.addContextData("queryVec", "1,2");

        TianjiEmbRecallInvoker.BuildResult result = invoker(config, context).buildAssemblyQueries(config, context);

        Assert.assertEquals(
                "select sku_id as recallItemId, vector_score('embedding_index') as matchScore from t where MATCHINDEX('embedding_index', '1,2&n=10')&&kvpair=databaseName:db;formatType:json;timeout:30",
                result.getAssemblyQueries().get(0));
    }

    @Test
    public void buildAssemblyQueriesShouldUseRecallTimeoutAsSqlTimeout() {
        TianjiRecallConfig config = baseConfig();
        config.setTimeout(45);

        ProcessContext context = ProcessContext.init();
        context.addContextData("queryVec", "1,2");

        TianjiEmbRecallInvoker.BuildResult result = invoker(config, context).buildAssemblyQueries(config, context);

        Assert.assertEquals(
                "select sku_id as recallItemId, vector_score('embedding_index') as matchScore from t where MATCHINDEX('embedding_index', '1,2&n=10')&&kvpair=timeout:45",
                result.getAssemblyQueries().get(0));
    }

    @Test
    public void buildAssemblyQueriesShouldKeepManualKvPairTimeout() {
        TianjiRecallConfig config = baseConfig();
        config.setTimeout(45);
        Map<String, String> kvPairs = new LinkedHashMap<>();
        kvPairs.put("timeout", "30");
        config.setKvPairs(kvPairs);

        ProcessContext context = ProcessContext.init();
        context.addContextData("queryVec", "1,2");

        TianjiEmbRecallInvoker.BuildResult result = invoker(config, context).buildAssemblyQueries(config, context);

        Assert.assertEquals(
                "select sku_id as recallItemId, vector_score('embedding_index') as matchScore from t where MATCHINDEX('embedding_index', '1,2&n=10')&&kvpair=timeout:30",
                result.getAssemblyQueries().get(0));
    }

    @Test
    public void buildAssemblyQueriesShouldKeepTemplateTimeout() {
        TianjiRecallConfig config = baseConfig();
        config.setAssemblyQuery(config.getAssemblyQuery() + "&&kvpair=databaseName:db;timeout:30");
        config.setTimeout(45);

        ProcessContext context = ProcessContext.init();
        context.addContextData("queryVec", "1,2");

        TianjiEmbRecallInvoker.BuildResult result = invoker(config, context).buildAssemblyQueries(config, context);

        Assert.assertEquals(
                "select sku_id as recallItemId, vector_score('embedding_index') as matchScore from t where MATCHINDEX('embedding_index', '1,2&n=10')&&kvpair=databaseName:db;timeout:30",
                result.getAssemblyQueries().get(0));
    }

    @Test
    public void buildAssemblyQueriesShouldFallbackTopNAndRejectBadDimension() {
        TianjiRecallConfig config = baseConfig();
        config.setEmbeddingDim(2);
        config.setTopNParamName("badTopN");

        ProcessContext context = ProcessContext.init();
        context.addContextData("queryVec", "1,2,3");
        context.addContextData("badTopN", "abc");

        TianjiEmbRecallInvoker.BuildResult result = invoker(config, context).buildAssemblyQueries(config, context);

        Assert.assertEquals(0, result.getTopN());
        Assert.assertTrue(result.getAssemblyQueries().isEmpty());
    }

    @Test
    public void buildAssemblyQueriesShouldReturnEmptyWhenTopNInvalidOrQueryVecEmpty() {
        TianjiRecallConfig config = baseConfig();
        config.setTopN(0);
        ProcessContext context = ProcessContext.init();
        context.addContextData("queryVec", "1,2");

        Assert
            .assertTrue(invoker(config, context).buildAssemblyQueries(config, context).getAssemblyQueries().isEmpty());

        config.setTopN(10);
        ProcessContext emptyVecContext = ProcessContext.init();
        emptyVecContext.addContextData("queryVec", "");
        Assert.assertTrue(invoker(config, emptyVecContext).buildAssemblyQueries(config, emptyVecContext)
            .getAssemblyQueries()
            .isEmpty());
    }

    @Test
    public void parseResponseShouldMapFieldsPkFieldAndStringScore() {
        TianjiRecallConfig config = baseConfig();
        config.setPkField("sku_id");
        BasicRecallInvokeParam param = new BasicRecallInvokeParam();
        param.recallConfig(config);
        param.processContext(ProcessContext.init());

        String response = "{\"sql_result\":{\"column_name\":[\"sku_id\",\"matchScore\",\"title\"],"
                + "\"data\":[[\"sku-1\",\"0.98\",\"hello\"]]}}";

        MatchDocs<SimpleDoc> docs = new TianjiEmbRecallInvoker("ds", param).parseResponse(response);

        Assert.assertEquals(1, docs.size());
        BasicRecallItem item = docs.getData().get(0).getFieldValue(BasicRecallFieldNameEnums.brBasicRecallItem);
        Assert.assertEquals("sku-1", item.recallItemId());
        Assert.assertEquals(Double.valueOf(0.98D), item.matchScore());
        Assert.assertEquals("hello", item.getFieldValue("title"));
        Assert.assertEquals(Type.video.getValue(), item.type().intValue());
    }

    @Test
    public void parseResponseShouldReturnEmptyWhenErrorInfoExists() {
        TianjiRecallConfig config = baseConfig();
        BasicRecallInvokeParam param = new BasicRecallInvokeParam();
        param.recallConfig(config);
        param.processContext(ProcessContext.init());

        String response = "{\"row_count\":0,\"total_time\":5.684,\"sql_query\":\"select * from t\","
                + "\"sql_result\":{\"data\":[],\"column_name\":[],\"column_type\":[]},"
                + "\"error_info\":{\"ErrorCode\":8020,\"Error\":\"run sql graph failed.\","
                + "\"Message\":\"Column 'version' not found in any table\"}}";

        MatchDocs<SimpleDoc> docs = new TianjiEmbRecallInvoker("ds", param).parseResponse(response);

        Assert.assertTrue(docs.getData().isEmpty());
    }

    @Test
    public void mergeAndLimitShouldDedupByHighScoreAndSort() {
        TianjiRecallConfig config = baseConfig();
        TianjiEmbRecallInvoker testInvoker = invoker(config, ProcessContext.init());
        MatchDocs<SimpleDoc> shardOne = new MatchDocs<>(Arrays.asList(doc("a", 0.1D), doc("b", 0.9D)));
        MatchDocs<SimpleDoc> shardTwo = new MatchDocs<>(Arrays.asList(doc("a", 0.8D), doc("c", null)));

        MatchDocs<SimpleDoc> merged = testInvoker.mergeAndLimit(Arrays.asList(shardOne, shardTwo), 2);

        Assert.assertEquals(2, merged.size());
        BasicRecallItem first = merged.getData().get(0).getFieldValue(BasicRecallFieldNameEnums.brBasicRecallItem);
        BasicRecallItem second = merged.getData().get(1).getFieldValue(BasicRecallFieldNameEnums.brBasicRecallItem);
        Assert.assertEquals("b", first.recallItemId());
        Assert.assertEquals("a", second.recallItemId());
        Assert.assertEquals(Double.valueOf(0.8D), second.matchScore());
    }

    private TianjiRecallConfig baseConfig() {
        TianjiRecallConfig config = new TianjiRecallConfig();
        config.setAssemblyQuery(
                "select sku_id as recallItemId, vector_score('embedding_index') as matchScore from t where MATCHINDEX('embedding_index', '{queryVec}&n={topN}')");
        config.setQueryVecParamName("queryVec");
        config.setTopN(10);
        config.setType(Type.video);
        return config;
    }

    private TianjiEmbRecallInvoker invoker(TianjiRecallConfig config, ProcessContext context) {
        BasicRecallInvokeParam param = new BasicRecallInvokeParam();
        param.recallConfig(config);
        param.processContext(context);
        return new TianjiEmbRecallInvoker("ds", param);
    }

    private FilterOperationConfig filter(String field, CompareOperationEnum operation, Object value) {
        FilterOperationConfig config = new FilterOperationConfig();
        config.setField(field);
        config.setOperation(operation);
        config.setValue(value);
        return config;
    }

    private SimpleDoc doc(String id, Double score) {
        BasicRecallItem item = new BasicRecallItem();
        item.recallItemId(id);
        item.recallItemKey(id);
        item.matchScore(score);
        SimpleDoc doc = new SimpleDoc();
        doc.setFieldValue(BasicRecallFieldNameEnums.brBasicRecallItem, item);
        doc.setScore(score);
        doc.setId(id);
        return doc;
    }

}
