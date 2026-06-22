package com.jd.gie.content.recall.basic.operator.third.rag;

import com.jd.fastjson.JSON;
import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.model.EmbRecallConfig;
import com.jd.gie.content.recall.basic.model.HttpConfig;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.http.HttpClient;
import com.jd.gie.content.recall.basic.operator.utils.http.HttpResponse;
import com.jd.gie.content.recall.basic.operator.utils.http.HttpUtil;
import com.jd.gie.content.recall.basic.operator.utils.registry.Ha3QrsSQLProviders;
import com.jd.gie.framework.common.util.spring.SpringUtils;
import okhttp3.OkHttpClient;
import org.apache.commons.lang3.StringUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

final class QrsSearchSqlHelper {

    private static final String SEARCH_SQL_PATH = "/QrsService/searchSql";

    private static final int LOG_MAX_LEN = 1024;

    private QrsSearchSqlHelper() {
    }

    static String appendKvPairs(String finalQuery, Map<String, String> kvPairs) {
        if (kvPairs == null || kvPairs.isEmpty()) {
            return finalQuery;
        }
        StringBuilder kvPairsBuilder = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, String> entry : kvPairs.entrySet()) {
            if (!first) {
                kvPairsBuilder.append(";");
            }
            kvPairsBuilder.append(entry.getKey()).append(":").append(entry.getValue());
            first = false;
        }
        if (finalQuery.contains("&&kvpair=")) {
            String trimmedQuery = StringUtils.stripEnd(finalQuery, null);
            String trailingWhitespace = finalQuery.substring(trimmedQuery.length());
            String separator = trimmedQuery.endsWith("&&kvpair=") || trimmedQuery.endsWith(";") ? "" : ";";
            return trimmedQuery + separator + kvPairsBuilder + trailingWhitespace;
        }
        return finalQuery + "&&kvpair=" + kvPairsBuilder;
    }

    static HttpResponse postSearchSql(String assemblyQuery, int timeoutMs, int defaultCallReadTimeoutMs,
            int defaultConnectTimeoutMs) {
        try {
            if (StringUtils.isBlank(assemblyQuery)) {
                LogUtil.error("assemblyQuery parameter is null");
                return null;
            }

            Ha3QrsSQLProviders ha3QrsSQLProviders = SpringUtils.getBean(Ha3QrsSQLProviders.class);
            HttpClient httpClient = ha3QrsSQLProviders == null ? null : ha3QrsSQLProviders.getProxy();
            if (httpClient == null) {
                LogUtil.warn("qrs http client is null");
                return null;
            }

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("assemblyQuery", assemblyQuery);
            String jsonBody = JSON.toJSONString(requestBody);
            String url = "http://" + httpClient.getHost() + ":" + httpClient.getPort() + SEARCH_SQL_PATH;

            HttpConfig httpConfig = httpClient.getHttpConfig();
            OkHttpClient client = HttpUtil.sharedOkHttpClient()
                .newBuilder()
                .callTimeout(resolveTimeout(timeoutMs,
                        timeout(httpConfig == null ? null : httpConfig.getCallTimeoutMs(), defaultCallReadTimeoutMs)),
                        TimeUnit.MILLISECONDS)
                .readTimeout(resolveTimeout(timeoutMs,
                        timeout(httpConfig == null ? null : httpConfig.getReadTimeoutMs(), defaultCallReadTimeoutMs)),
                        TimeUnit.MILLISECONDS)
                .connectTimeout(
                        timeout(httpConfig == null ? null : httpConfig.getConnTimeoutMs(), defaultConnectTimeoutMs),
                        TimeUnit.MILLISECONDS)
                .build();

            LogUtil.info("assemblyQuery={}", truncate(assemblyQuery));
            HttpResponse response = HttpUtil.httpPostCallInternal(client, url, HttpUtil.HttpMethod.POST, jsonBody,
                    Collections.emptyMap());
            if (response == null) {
                LogUtil.warn("search failed with null response");
                return null;
            }
            if (!response.isSuccessful()) {
                LogUtil.warn("search failed with response code: {}", response.getStatusCode());
                return null;
            }
            return response;
        }
        catch (Exception e) {
            LogUtil.error("HTTP recall request failed", e);
            return null;
        }
    }

    static MatchDocs<SimpleDoc> parseSqlResultResponse(String response, BasicRecallInvokeParam invokeParam) {
        try {
            LogUtil.info("response:{}", truncate(response));
            Map<String, Object> responseMap = JSON.parseObject(response, Map.class);
            if (hasErrorInfo(responseMap)) {
                logErrorInfo(responseMap, response);
                return MatchDocs.EMPTY_DOCS;
            }

            Object sqlResultObj = responseMap.get("sql_result");
            if (sqlResultObj == null) {
                LogUtil.warn("No sql_result found in response");
                return MatchDocs.EMPTY_DOCS;
            }

            Map<String, Object> sqlResult = getObjectMap(sqlResultObj);
            Object dataObj = sqlResult.get("data");
            Object colNamesObj = sqlResult.get("column_name");
            if (dataObj == null || colNamesObj == null) {
                LogUtil.warn("Missing data or column_name in sql_result");
                return MatchDocs.EMPTY_DOCS;
            }

            List<List<Object>> dataList = (List<List<Object>>) dataObj;
            List<String> columnNames = (List<String>) colNamesObj;
            java.util.ArrayList<SimpleDoc> simpleDocs = new java.util.ArrayList<>();
            EmbRecallConfig recallConfig = (EmbRecallConfig) invokeParam.recallConfig();

            for (List<Object> row : dataList) {
                SimpleDoc doc = new SimpleDoc();
                BasicRecallItem recallItem = new BasicRecallItem();
                for (int i = 0; i < columnNames.size() && i < row.size(); i++) {
                    String columnName = columnNames.get(i);
                    Object value = normalizeColumnValue(columnName, row.get(i));
                    recallItem.setFieldValue(columnName, value);
                }
                recallItem.recallItemKey(recallItem.recallItemId());
                recallItem.type(invokeParam.recallConfig().getType().getValue());
                if (recallConfig != null && recallConfig.getRowConfig() != null) {
                    recallConfig.getRowConfig().forEach(recallItem::setFieldValue);
                }
                doc.setFieldValue(BasicRecallFieldNameEnums.brBasicRecallItem, recallItem);
                doc.setScore(recallItem.matchScore());
                if (recallConfig != null && recallConfig.getPkField() != null) {
                    Object value = recallItem.getFieldValue(recallConfig.getPkField());
                    if (value != null) {
                        recallItem.recallItemId(value.toString());
                    }
                }
                recallItem.recallItemKey(recallItem.recallItemId());
                simpleDocs.add(doc);
            }
            return new MatchDocs<>(simpleDocs);
        }
        catch (Exception e) {
            LogUtil.error("Failed to parse response: {}", truncate(response), e);
            return MatchDocs.EMPTY_DOCS;
        }
    }

    private static int resolveTimeout(int overrideTimeoutMs, int configTimeoutMs) {
        return overrideTimeoutMs > 0 ? overrideTimeoutMs : configTimeoutMs;
    }

    private static int timeout(Integer configTimeoutMs, int defaultTimeoutMs) {
        return configTimeoutMs != null && configTimeoutMs > 0 ? configTimeoutMs : defaultTimeoutMs;
    }

    private static boolean hasErrorInfo(Map<String, Object> responseMap) {
        Map<String, Object> errorInfo = getObjectMap(responseMap == null ? null : responseMap.get("error_info"));
        if (errorInfo.isEmpty()) {
            return false;
        }
        Object errorCode = errorInfo.get("ErrorCode");
        if (errorCode != null) {
            return !"0".equals(String.valueOf(errorCode));
        }
        String error = stringValue(errorInfo.get("Error"));
        return StringUtils.isNotBlank(error) && !"ERROR_NONE".equalsIgnoreCase(error)
                || StringUtils.isNotBlank(stringValue(errorInfo.get("Message")));
    }

    private static void logErrorInfo(Map<String, Object> responseMap, String response) {
        Map<String, Object> errorInfo = getObjectMap(responseMap.get("error_info"));
        LogUtil.error(
                "search returned error_info, errorCode={}, error={}, message={}, rowCount={}, totalTime={}, sqlQuery={}, response={}",
                errorInfo.get("ErrorCode"), truncate(stringValue(errorInfo.get("Error"))),
                truncate(stringValue(errorInfo.get("Message"))), responseMap.get("row_count"),
                responseMap.get("total_time"), truncate(stringValue(responseMap.get("sql_query"))), truncate(response));
    }

    private static Map<String, Object> getObjectMap(Object value) {
        if (!(value instanceof Map)) {
            return Collections.emptyMap();
        }
        return (Map<String, Object>) value;
    }

    private static String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Object normalizeColumnValue(String columnName, Object value) {
        if (!"matchScore".equals(columnName) || !(value instanceof String)) {
            return value;
        }
        try {
            return Double.parseDouble((String) value);
        }
        catch (NumberFormatException e) {
            return value;
        }
    }

    static String truncate(String value) {
        if (value == null || value.length() <= LOG_MAX_LEN) {
            return value;
        }
        return value.substring(0, LOG_MAX_LEN) + "...";
    }

}
