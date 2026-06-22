package com.jd.gie.content.recall.basic.operator.third.rag;

import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.model.Ha3RecallConfig;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.TianjiRecallConfig;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.framework.common.config.enums.Type;
import org.junit.Assert;
import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

public class QrsSearchSqlHelperTest {

    @Test
    public void appendKvPairsShouldPreserveOrder() {
        Map<String, String> kvPairs = new LinkedHashMap<>();
        kvPairs.put("databaseName", "database");
        kvPairs.put("formatType", "full_json");

        String sql = QrsSearchSqlHelper.appendKvPairs("select * from t", kvPairs);

        Assert.assertEquals("select * from t&&kvpair=databaseName:database;formatType:full_json", sql);
    }

    @Test
    public void appendKvPairsShouldAppendToExistingKvPair() {
        Map<String, String> kvPairs = new LinkedHashMap<>();
        kvPairs.put("timeout", "30");

        String sql = QrsSearchSqlHelper.appendKvPairs("select * from t&&kvpair=databaseName:database", kvPairs);

        Assert.assertEquals("select * from t&&kvpair=databaseName:database;timeout:30", sql);
    }

    @Test
    public void tianjiParserShouldHandleErrorInfoAndStringScore() {
        TianjiRecallConfig config = new TianjiRecallConfig();
        config.setPkField("sku_id");
        config.setType(Type.video);
        BasicRecallInvokeParam param = new BasicRecallInvokeParam();
        param.recallConfig(config);

        String response = "{\"sql_result\":{\"column_name\":[\"sku_id\",\"matchScore\"],"
                + "\"data\":[[\"sku-1\",\"0.75\"]]}}";
        MatchDocs<SimpleDoc> docs = QrsSearchSqlHelper.parseSqlResultResponse(response, param);

        BasicRecallItem item = docs.getData().get(0).getFieldValue(BasicRecallFieldNameEnums.brBasicRecallItem);
        Assert.assertEquals("sku-1", item.recallItemId());
        Assert.assertEquals(Double.valueOf(0.75D), item.matchScore());
        Assert.assertNull(docs.getData().get(0).getId());

        String errorResponse = "{\"row_count\":0,\"sql_result\":{\"data\":[],\"column_name\":[]},"
                + "\"error_info\":{\"ErrorCode\":8020,\"Message\":\"bad sql\"}}";
        Assert.assertTrue(QrsSearchSqlHelper.parseSqlResultResponse(errorResponse, param).getData().isEmpty());
    }

    @Test
    public void ha3ParserShouldHandleErrorInfoAndStringScore() {
        Ha3RecallConfig config = new Ha3RecallConfig();
        config.setPkField("sku_id");
        config.setType(Type.video);
        BasicRecallInvokeParam param = new BasicRecallInvokeParam();
        param.recallConfig(config);

        String response = "{\"sql_result\":{\"column_name\":[\"sku_id\",\"matchScore\"],"
                + "\"data\":[[\"sku-1\",\"0.75\"]]}}";
        MatchDocs<SimpleDoc> docs = QrsSearchSqlHelper.parseSqlResultResponse(response, param);

        BasicRecallItem item = docs.getData().get(0).getFieldValue(BasicRecallFieldNameEnums.brBasicRecallItem);
        Assert.assertEquals("sku-1", item.recallItemId());
        Assert.assertEquals(Double.valueOf(0.75D), item.matchScore());
        Assert.assertEquals(Double.valueOf(0.75D), docs.getData().get(0).getScore());
        Assert.assertNull(docs.getData().get(0).getId());

        String errorResponse = "{\"row_count\":0,\"sql_result\":{\"data\":[],\"column_name\":[]},"
                + "\"error_info\":{\"ErrorCode\":8020,\"Message\":\"bad sql\"}}";
        Assert.assertTrue(QrsSearchSqlHelper.parseSqlResultResponse(errorResponse, param).getData().isEmpty());

        String successWithErrorInfoResponse = "{\"row_count\":1,"
                + "\"sql_result\":{\"column_name\":[\"sku_id\",\"matchScore\"]," + "\"data\":[[\"sku-2\",\"0.88\"]]},"
                + "\"error_info\":{\"Message\":\"\",\"Error\":\"ERROR_NONE\",\"ErrorCode\":0}}";
        Assert.assertEquals(1,
                QrsSearchSqlHelper.parseSqlResultResponse(successWithErrorInfoResponse, param).getData().size());
    }

}
