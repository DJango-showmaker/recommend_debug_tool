package com.jd.gie.content.recall.basic.operator.third.rag;

import com.google.common.base.Joiner;
import com.google.common.collect.Maps;
import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.model.*;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.SimpleHttpRecallInvoker;
import com.jd.gie.content.recall.basic.operator.third.es.*;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RequestUtils;
import com.jd.gie.content.recall.basic.operator.utils.vearch.*;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
public class VearchEmbRecallInvoker extends SimpleHttpRecallInvoker {

    private static final Joiner FILTERS_JOINER = Joiner.on(" AND");

    private VearchDataSourceConfig vearchConfig;

    @Getter
    private Object service;

    public VearchEmbRecallInvoker() {
    }

    public VearchEmbRecallInvoker(String dataSource, BasicRecallInvokeParam invokeParam) {
        super(dataSource, invokeParam);
    }

    @Override
    public Opt16<MatchDocs<SimpleDoc>> doInvoke() {
        if (vearchConfig != null) {
            service = BasicRecallDataSourceFactory.getDataSourceClient(BasicRecallDataSourceType.VEARCH, vearchConfig);
            return super.doInvoke();
        }
        else {
            Opt16<VearchDataSourceConfig> configOpt = JsonUtils.getObjectFromGlobal(
                    RecConfigManager.getInstance().getGlobalConfig(), getDataSource(), VearchDataSourceConfig.class);
            if (configOpt.isPresent()) {
                service = configOpt
                    .map(config -> BasicRecallDataSourceFactory.getDataSourceClient(BasicRecallDataSourceType.VEARCH,
                            config))
                    .orElseThrow(RuntimeException::new, "构建vearch client失败,data source:" + getDataSource());
                return super.doInvoke();
            }
            else {
                LogUtil.error("Failed to get vearch source config, {} dataSource:{}", ContextUtils.getNodeId(),
                        getDataSource());
                return Opt16.empty();
            }
        }
    }

    @Override
    public Map<String, Object> requestParse() {
        VearchRecallConfig recallConfig = (VearchRecallConfig) basicInvokeParam.recallConfig();
        Map<String, Object> requestParams = Maps.newHashMap();
        String queryVec = (String) RequestUtils
            .getProcessContextValue(basicInvokeParam.processContext(), recallConfig.getQueryVecParamName())
            .orElse(null);
        if (queryVec == null || queryVec.isEmpty()) {
            throw new RuntimeException("request query vec empty");
        }
        SearchReq searchReq = new SearchReq();
        searchReq.setDbName(recallConfig.getDbName());
        searchReq.setSpaceName(recallConfig.getSpaceName());
        searchReq.setSearchField(recallConfig.getEmbIndexName());
        try {
            double[] searchVec = Arrays.stream(queryVec.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .mapToDouble(Double::parseDouble)
                .toArray();
            searchReq.setSearchVec(searchVec);
        }
        catch (NumberFormatException e) {
            throw new RuntimeException("queryVec format error: " + queryVec, e);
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
        searchReq.setTopk(topN);
        searchReq.setVecIndexType(SearchReq.VecIndexType.HNSW);
        SearchReq.HnswParam hnswParam = new SearchReq.HnswParam();
        if (recallConfig.getMetricType() != null) {
            hnswParam.setMetricType(recallConfig.getMetricType());
        }
        if (recallConfig.getEfSearch() > 0) {
            hnswParam.setEfSearch(recallConfig.getEfSearch());
        }
        searchReq.setHnswParam(hnswParam);
        searchReq.setFields(recallConfig.getSourceFields());

        List<VearchFilter.FilterConfig> filterConfigs = new ArrayList<>();
        if (recallConfig.getReqFilters() != null && !recallConfig.getReqFilters().isEmpty()) {
            filterConfigs.addAll(recallConfig.getReqFilters().stream().map((config) -> {
                Object reqValue = ProcessContextUtil
                    .getValueFromProcessContext(basicInvokeParam.processContext(), config.getValue().toString())
                    .orElse(null);
                if (reqValue != null) {
                    return VearchFilter.FilterConfig.builder()
                        .vearchFieldName(config.getField())
                        .operate(config.getOperation().getSymbol())
                        .operateValue(reqValue)
                        .build();
                }
                else {
                    return null;
                }
            }).filter(Objects::nonNull).collect(Collectors.toList()));
        }

        if (recallConfig.getDefaultFilters() != null && !recallConfig.getDefaultFilters().isEmpty()) {
            filterConfigs.addAll(recallConfig.getDefaultFilters().stream().map((config) -> {
                if (config.getValue() != null) {
                    return VearchFilter.FilterConfig.builder()
                        .vearchFieldName(config.getField())
                        .operate(config.getOperation().getSymbol())
                        .operateValue(config.getValue())
                        .build();
                }
                else {
                    return null;
                }
            }).filter(Objects::nonNull).collect(Collectors.toList()));
        }

        VearchFilter filter = VearchFilter.getConditions(null, filterConfigs);
        searchReq.setFilters(filter);
        searchReq.setMinScore((float) recallConfig.getMinScore());

        requestParams.put("searchReq", searchReq);
        VearchMetaInfo vearchMetaInfo = new VearchMetaInfo();
        VearchClient client = (VearchClient) getService();
        vearchMetaInfo = vearchMetaInfo.setDbName(recallConfig.getDbName())
            .setSpaceName(recallConfig.getSpaceName())
            .setUserName(client.getDataSourceConfig().getUserName())
            .setPassWord(client.getDataSourceConfig().getPassword())
            .setHttpConfig(client.getDataSourceConfig().getHttpConfig());
        requestParams.put("metaInfo", vearchMetaInfo);

        return requestParams;
    }

    @Override
    protected MatchDocs<SimpleDoc> getHttpRecallResult(Map<String, Object> param) {
        try {
            VearchClient client = (VearchClient) getService();
            VearchMetaInfo vearchMetaInfo = (VearchMetaInfo) param.get("metaInfo");
            SearchReq searchReq = (SearchReq) param.get("searchReq");
            List<Doc> searchResult = client.vectorSearch(vearchMetaInfo, searchReq);
            EmbRecallConfig recallConfig = (EmbRecallConfig) basicInvokeParam.recallConfig();
            if (CollectionUtils.isNotEmpty(searchResult)) {
                return MatchDocs.toMatchDocs(searchResult.stream().map(doc -> {
                    BasicRecallItem recallItem = new BasicRecallItem();
                    recallItem.recallItemId(doc.getDocId());
                    recallItem.matchScore(doc.getScore());
                    recallItem.type(basicInvokeParam.recallConfig().getType().getValue());
                    if (doc.getDocData() != null) {
                        doc.getDocData().forEach(recallItem::setFieldValue);
                    }
                    if (basicInvokeParam.recallConfig().getRowConfig() != null) {
                        basicInvokeParam.recallConfig().getRowConfig().forEach(recallItem::setFieldValue);
                    }
                    SimpleDoc result = new SimpleDoc();
                    result.setFieldValue(BasicRecallFieldNameEnums.brBasicRecallItem, recallItem);
                    result.setScore(recallItem.matchScore());
                    if (recallConfig != null && recallConfig.getPkField() != null) {
                        Object value = recallItem.getFieldValue(recallConfig.getPkField());
                        if (value != null) {
                            recallItem.recallItemId(value.toString());
                        }
                    }
                    recallItem.recallItemKey(recallItem.recallItemId());
                    return result;
                }).collect(Collectors.toList()));
            }
            else {
                return MatchDocs.EMPTY_DOCS;
            }
        }
        catch (Exception e) {
            LogUtil.error("vearch recall failed", e);
            return MatchDocs.EMPTY_DOCS;
        }
    }

}
