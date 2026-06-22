package com.jd.gie.content.recall.basic.operator.third.rag;

import cn.hutool.core.collection.CollectionUtil;
import com.google.common.base.Joiner;
import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.model.*;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.SimpleHttpRecallInvoker;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RequestUtils;
import com.jd.gie.content.recall.basic.operator.utils.http.HttpResponse;
import com.jd.gie.core.model.util.NumberUtils;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

@Slf4j
public class Ha3EmbRecallInvoker extends SimpleHttpRecallInvoker {

    private static final Joiner FILTERS_JOINER = Joiner.on(" AND");

    public Ha3EmbRecallInvoker() {
    }

    public Ha3EmbRecallInvoker(String dataSource, BasicRecallInvokeParam invokeParam) {
        super(dataSource, invokeParam);
    }

    @Override
    public Map<String, Object> requestParse() {
        Ha3RecallConfig recallConfig = (Ha3RecallConfig) basicInvokeParam.recallConfig();
        String assemblyQuery = recallConfig.getAssemblyQuery();
        // "select sku_id, vector_score('embedding_index') from
        // cu_comment_image_emb_details_v2 where MATCHINDEX('embedding_index',
        // '{queryVec}&n={topN}')&&kvpair=databaseName:database;formatType:full_json"
        String queryVec = (String) RequestUtils
            .getProcessContextValue(basicInvokeParam.processContext(), recallConfig.getQueryVecParamName())
            .orElse(null);
        if (queryVec == null || queryVec.isEmpty()) {
            throw new RuntimeException("request query vec empty");
        }
        int topN = 0;
        if (recallConfig.getTopNParamName() != null) {
            Object tempVal = RequestUtils
                .getProcessContextValue(basicInvokeParam.processContext(), recallConfig.getTopNParamName())
                .orElse(null);
            if (tempVal == null) {
                topN = recallConfig.getTopN();
            }
            else {
                try {
                    topN = NumberUtils.parseNumber(tempVal.toString(), Integer.class);
                }
                catch (Exception e) {
                    LogUtil.warn("request topN format wrong " + tempVal);
                    topN = recallConfig.getTopN();
                }
            }
        }
        else {
            topN = recallConfig.getTopN();
        }
        if (topN <= 0) {
            throw new RuntimeException("topN must be greater than 0");
        }

        String finalQuery = assemblyQuery.replace("{queryVec}", queryVec).replace("{topN}", String.valueOf(topN));

        if (CollectionUtil.isNotEmpty(recallConfig.getReqFilters())) {
            List<String> filters = buildReqFilterQuery(recallConfig);
            if (CollectionUtil.isNotEmpty(filters)) {
                finalQuery = finalQuery + " AND " + FILTERS_JOINER.join(filters);
            }
        }

        if (CollectionUtil.isNotEmpty(recallConfig.getDefaultFilters())) {
            List<String> filters = buildDefaultFilterQuery(recallConfig);
            if (CollectionUtil.isNotEmpty(filters)) {
                finalQuery = finalQuery + " AND " + FILTERS_JOINER.join(filters);
            }
        }

        Map<String, Object> requestParams = Maps.newHashMap();
        finalQuery = QrsSearchSqlHelper.appendKvPairs(finalQuery, recallConfig.getKvPairs());
        requestParams.put("assemblyQuery", finalQuery);
        LogUtil.info("assemblyQuery={}", finalQuery);
        return requestParams;
    }

    private List<String> buildReqFilterQuery(EmbRecallConfig recallConfig) {
        if (recallConfig.getReqFilters() == null) {
            return null;
        }
        List<String> filters = new ArrayList<>(recallConfig.getReqFilters().size());
        recallConfig.getReqFilters().forEach((op) -> {
            Object reqValue = RequestUtils
                .getProcessContextValue(basicInvokeParam.processContext(), op.getValue().toString())
                .orElse(null);
            if (reqValue != null) {
                filters.add(op.getField() + op.getOperation().getSymbol() + reqValue);
            }
        });
        return filters;
    }

    private List<String> buildDefaultFilterQuery(EmbRecallConfig recallConfig) {
        if (recallConfig.getReqFilters() == null) {
            return null;
        }
        List<String> filters = new ArrayList<>(recallConfig.getReqFilters().size());
        recallConfig.getReqFilters().forEach((op) -> {
            filters.add(op.getField() + op.getOperation().getSymbol() + op.getValue());
        });
        return filters;
    }

    @Override
    protected MatchDocs<SimpleDoc> getHttpRecallResult(Map<String, Object> param) {
        try {
            String assemblyQuery = (String) param.get("assemblyQuery");
            if (assemblyQuery == null) {
                LogUtil.error("assemblyQuery parameter is null");
                return MatchDocs.EMPTY_DOCS;
            }

            HttpResponse response = QrsSearchSqlHelper.postSearchSql(assemblyQuery, this.timeout, 0, 0);
            if (response == null) {
                return MatchDocs.EMPTY_DOCS;
            }
            return parseResponse(response.getBody());
        }
        catch (Exception e) {
            LogUtil.error("HTTP recall request failed", e);
            return MatchDocs.EMPTY_DOCS;
        }
    }

    private MatchDocs<SimpleDoc> parseResponse(String response) {
        return QrsSearchSqlHelper.parseSqlResultResponse(response, basicInvokeParam);
    }

}
