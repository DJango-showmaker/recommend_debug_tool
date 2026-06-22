package com.jd.gie.content.recall.basic.operator.utils.vearch;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;
import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import com.jd.component.http.DongHttp;
import com.jd.framework.thread.core.spring.DongThreadPoolTaskExecutorBean;
import com.jd.gie.content.recall.basic.model.HttpConfig;
import com.jd.gie.content.recall.basic.model.VearchDataSourceConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.MonitorHelper;
import com.jd.gie.content.recall.basic.operator.utils.http.HttpResponse;
import com.jd.gie.content.recall.basic.operator.utils.http.HttpUtil;
import com.jd.gie.content.recall.basic.operator.utils.http.MultiCallUtils;
import com.jd.gie.framework.common.util.MapUtils;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import lombok.Data;
import okhttp3.Credentials;
import okhttp3.OkHttpClient;
import org.apache.commons.lang3.StringUtils;

import javax.annotation.Resource;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Data
public class VearchClient {

    private VearchDataSourceConfig dataSourceConfig;

    public VearchClient(VearchDataSourceConfig dataSourceConfig) {
        this.dataSourceConfig = dataSourceConfig;
    }

    /**
     * Vearch 客户端耗时监控 监控名：operateVearch 标签：methodName, dbName, spaceName
     * @param methodName 方法名称
     * @param dbName 数据库名称
     * @param spaceName space 名称或别名
     * @param success 是否成功
     * @param costMs 耗时（毫秒）
     */
    protected void reportMonitor(String methodName, String dbName, String spaceName, boolean success, long costMs) {
        Map<String, String> tagMap = Maps.newLinkedHashMap();
        tagMap.put("methodName", methodName);
        tagMap.put("dbName", dbName);
        tagMap.put("spaceName", spaceName);
        MethodExecutionWatcher watcher = MonitorHelper.getHistogramWatcher("operate.db.vearch",
                (LinkedHashMap<String, String>) tagMap);
        if (!success) {
            watcher.fault();
        }
        watcher.closeWithElapsedTime(costMs, TimeUnit.MILLISECONDS);
    }

    @Resource(name = "rpcThreadPool")
    private DongThreadPoolTaskExecutorBean rpcPoolExecutor;

    /**
     * 构建认证头 如果 VearchMetaInfo 中有 userName 和 passWord，则构建 Basic Auth 认证头
     * @param vearchMetaInfo Vearch 元数据信息
     * @param httpConfig HTTP 配置（可能已包含 headers）
     * @return 合并后的 headers Map
     */
    private Map<String, String> buildHeaders(VearchMetaInfo vearchMetaInfo, HttpConfig httpConfig) {
        Map<String, String> headers = new HashMap<>();

        // 先添加 httpConfig 中已有的 headers
        if (httpConfig != null && httpConfig.getHeaders() != null) {
            headers.putAll(httpConfig.getHeaders());
        }

        // 如果 httpConfig 中没有 Authorization 头，且 VearchMetaInfo 中有 userName 和 passWord，则构建
        // Basic Auth
        if (!headers.containsKey("Authorization") && vearchMetaInfo != null) {
            String userName = vearchMetaInfo.getUserName();
            String passWord = vearchMetaInfo.getPassWord();
            if (StringUtils.isNotBlank(userName) && StringUtils.isNotBlank(passWord)) {
                String credential = Credentials.basic(userName, passWord);
                headers.put("Authorization", credential);
            }
        }

        return headers;
    }

    /**
     * 插入向量数据
     * @param
     * @return 插入结果
     */
    public boolean insert(VearchMetaInfo vearchMetaInfo, Doc doc) {

        long startMs = System.currentTimeMillis();
        boolean success = false;
        String dbName = vearchMetaInfo.getDbName();
        String spaceName = vearchMetaInfo.getSpaceName();
        try {
            if (StringUtils.isBlank(dbName) || StringUtils.isBlank(spaceName) || Doc.empty(doc)) {
                LogUtil.warn("invalid params! dbName:{}, spaceName:{}", dbName, spaceName);
                return false;
            }
            if (Objects.isNull(vearchMetaInfo)) {
                LogUtil.warn("not find vearchMetaInfo! dbName:{}, spaceName:{}", dbName, spaceName);
            }
            HttpConfig httpConfig = vearchMetaInfo.getHttpConfig();

            String url = String.format("%s/document/upsert", httpConfig.getUrl());

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("db_name", dbName);
            requestBody.put("space_name", spaceName);
            requestBody.put("documents", Collections.singletonList(doc.getData()));
            String jsonBody = JSON.toJSONString(requestBody);

            OkHttpClient client = DongHttp.okHttp()
                .custom()
                .callTimeout(httpConfig.getCallTimeoutMs(), TimeUnit.MILLISECONDS)
                .readTimeout(httpConfig.getReadTimeoutMs(), TimeUnit.MILLISECONDS)
                .connectTimeout(httpConfig.getConnTimeoutMs(), TimeUnit.MILLISECONDS)
                .build();
            Map<String, String> headers = buildHeaders(vearchMetaInfo, httpConfig);
            HttpResponse response = HttpUtil.httpPostCallInternal(client, url, HttpUtil.HttpMethod.POST, jsonBody,
                    headers);
            if (Objects.isNull(response) || !response.isSuccessful()) {
                LogUtil.warn("inserts failed! dbName:{}, spaceName:{}, response:{}", dbName, spaceName, response);
                return false;
            }
            VearchResponseDTO<VearchResponseDTO.UpsertData> vearchRsp = JSON.parseObject(response.getBody(),
                    new TypeReference<VearchResponseDTO<VearchResponseDTO.UpsertData>>() {
                    });
            if (Objects.isNull(vearchRsp) || vearchRsp.getCode() != 0) {
                LogUtil.warn("Failed to insert document to Vearch, response: {}", vearchRsp);
                return false;
            }
            LogUtil.info("insert reault:{}", JSON.toJSONString(vearchRsp.getData().getItems()));
            // 检查内层的业务错误码
            if (vearchRsp.getCode() != 0 || Objects.isNull(vearchRsp.getData()) || vearchRsp.getData().getTotal() < 1) {
                LogUtil.warn("Failed to insert document to Vearch, response: {}", vearchRsp);
                return false;
            }
            success = true;
            return true;
        }
        catch (Exception e) {
            LogUtil.warn("Failed to insert document to Vearch", e);
            return false;
        }
        finally {
            reportMonitor("insert", dbName, spaceName, success, System.currentTimeMillis() - startMs);
        }
    }

    private Map<String, Object> buildIndexParam(SearchReq searchReq) {
        Map<String, Object> indexParams = new HashMap<>();
        // InnerProduct
        if (SearchReq.VecIndexType.HNSW.equals(searchReq.getVecIndexType())) {
            if (searchReq.getHnswParam() != null && searchReq.getHnswParam().getMetricType() != null) {
                indexParams.put("metric_type", searchReq.getHnswParam().getMetricType());
            }
            if (searchReq.getHnswParam() != null && searchReq.getHnswParam().getEfSearch() > 0) {
                indexParams.put("efSearch", searchReq.getHnswParam().getEfSearch());
            }
        }
        return indexParams;
    }

    /**
     * 向量相似性搜索
     * @return 搜索结果列表
     */
    public List<Doc> vectorSearch(VearchMetaInfo vearchMetaInfo, SearchReq searchReq) {
        long startMs = System.currentTimeMillis();
        boolean success = false;
        String dbName = null;
        String spaceName = null;
        try {
            if (Objects.isNull(vearchMetaInfo)) {
                LogUtil.warn("vearchMetaInfo is null");
            }
            dbName = vearchMetaInfo.getDbName();
            spaceName = vearchMetaInfo.getSpaceName();
            HttpConfig httpConfig = vearchMetaInfo.getHttpConfig();
            String url = String.format("%s/document/search", httpConfig.getUrl());

            // 构建搜索请求，基于Python代码的结构
            Map<String, Object> searchData = new HashMap<>();
            // 构建vectors数组
            List<Map<String, Object>> vectors = new ArrayList<>();
            Map<String, Object> vectorField = new HashMap<>();
            vectorField.put("field", searchReq.getSearchField());
            vectorField.put("feature", searchReq.getSearchVec());
            vectors.add(vectorField);
            searchData.put("vectors", vectors);
            // 构建index_params
            searchData.put("index_params", buildIndexParam(searchReq));
            // 设置最小分数阈值
            searchData.put("min_score", searchReq.getMinScore());
            // 指定返回字段
            searchData.put("fields", searchReq.getFields());
            if (Objects.nonNull(searchReq.getFilters())) {
                searchData.put("filters", searchReq.getFilters());
            }
            // 设置限制数量
            searchData.put("limit", searchReq.getTopk());
            // 设置数据库和空间名称
            searchData.put("db_name", dbName);
            searchData.put("space_name", spaceName);
            String jsonBody = JSON.toJSONString(searchData);

            OkHttpClient client = DongHttp.okHttp()
                .custom()
                .callTimeout(httpConfig.getCallTimeoutMs(), TimeUnit.MILLISECONDS)
                .readTimeout(httpConfig.getReadTimeoutMs(), TimeUnit.MILLISECONDS)
                .connectTimeout(httpConfig.getConnTimeoutMs(), TimeUnit.MILLISECONDS)
                .build();
            Map<String, String> headers = buildHeaders(vearchMetaInfo, httpConfig);
            HttpResponse response = HttpUtil.httpPostCallInternal(client, url, HttpUtil.HttpMethod.POST, jsonBody,
                    headers);
            if (Objects.isNull(response) || !response.isSuccessful()) {
                LogUtil.warn("inserts failed! dbName:{}, spaceName:{}, response:{}", dbName, spaceName, response);
                return null;
            }
            VearchResponseDTO<VearchResponseDTO.SearchData> vearchRsp = JSON.parseObject(response.getBody(),
                    new TypeReference<VearchResponseDTO<VearchResponseDTO.SearchData>>() {
                    });
            if (Objects.isNull(vearchRsp) || vearchRsp.getCode() != 0) {
                LogUtil.warn("Failed to search vectors in Vearch, response: {}", vearchRsp);
                return null;
            }

            List<Doc> results = new ArrayList<>();
            VearchResponseDTO.SearchData searchResult = vearchRsp.getData();

            if (LogUtil.isDebugEnabled()) {
                LogUtil.debug("search result: {}", JSON.toJSONString(searchResult.getDocuments()));
            }

            if (searchResult != null && CollectionUtils.isNotEmpty(searchResult.getDocuments())) {
                for (Map<String, Object> document : searchResult.getDocuments().get(0)) {
                    if (document.containsKey("_score")
                            && Double.valueOf(document.get("_score").toString()) >= searchReq.getMinScore()) {
                        results.add(new Doc(document));
                    }
                }
            }
            success = true;
            return results;
        }
        catch (Exception e) {
            LogUtil.warn("Failed to search vectors in Vearch", e);
            return null;
        }
        finally {
            if (dbName != null && spaceName != null) {
                reportMonitor("vectorSearch", dbName, spaceName, success, System.currentTimeMillis() - startMs);
            }
        }
    }

    public List<Boolean> batchInsert(VearchMetaInfo vearchMetaInfo, List<Doc> docList) {
        long startMs = System.currentTimeMillis();
        boolean success = false;
        List<Boolean> result = Lists.newArrayList();
        String dbName = vearchMetaInfo.getDbName();
        String spaceName = vearchMetaInfo.getSpaceName();
        try {
            int timeoutMs = vearchMetaInfo.getHttpConfig().getCallTimeoutMs();
            MultiCallUtils.Request multiCallReq = new MultiCallUtils.Request(timeoutMs, "batchInsert",
                    rpcPoolExecutor.getThreadPoolExecutor(), Maps.newHashMap());
            for (Doc doc : docList) {
                multiCallReq.getRemoteCallFunctorMap().put(doc.getDocId(), () -> insert(vearchMetaInfo, doc));
            }
            MultiCallUtils.Response multiCallRsp = MultiCallUtils.call(multiCallReq);
            if (multiCallRsp.getErrcode() != 0) {
                LogUtil.warn("multi call vearch insert failed! multiCallRsp:{}", multiCallRsp);
            }
            else {
                success = true;
            }
            for (Doc doc : docList) {
                result.add(multiCallRsp.getValue(doc.getDocId(), false));
            }
            return result;
        }
        finally {
            reportMonitor("batchInsert", dbName, spaceName, success, System.currentTimeMillis() - startMs);
        }
    }

    public List<List<Doc>> batchVectorSearch(VearchMetaInfo vearchMetaInfo, List<SearchReq> searchReqList) {
        long startMs = System.currentTimeMillis();
        boolean success = false;
        List<List<Doc>> result = Lists.newArrayList();
        String dbName = vearchMetaInfo.getDbName();
        String spaceName = vearchMetaInfo.getSpaceName();
        try {
            int timeoutMs = vearchMetaInfo.getHttpConfig().getCallTimeoutMs();
            MultiCallUtils.Request multiCallReq = new MultiCallUtils.Request(timeoutMs, "batchInsert",
                    rpcPoolExecutor.getThreadPoolExecutor(), Maps.newHashMap());
            for (int i = 0; i < searchReqList.size(); i++) {
                SearchReq searchReq = searchReqList.get(i);
                multiCallReq.getRemoteCallFunctorMap()
                    .put(Integer.toString(i), () -> vectorSearch(vearchMetaInfo, searchReq));
            }
            MultiCallUtils.Response multiCallRsp = MultiCallUtils.call(multiCallReq);
            if (multiCallRsp.getErrcode() != 0) {
                LogUtil.warn("multi call vearch insert failed! multiCallRsp:{}", multiCallRsp);
            }
            else {
                success = true;
            }
            for (int i = 0; i < searchReqList.size(); i++) {
                result.add(multiCallRsp.getValue(Integer.toString(i), null));
            }
            return result;
        }
        finally {
            reportMonitor("batchVectorSearch", dbName, spaceName, success, System.currentTimeMillis() - startMs);
        }
    }

    /**
     * 切换别名 将别名指向新的 space
     * @param dbName 数据库名称
     * @param aliasName 别名
     * @param targetSpaceName 目标 space 名称
     * @param createIfNotExists 如果 space 不存在是否创建
     * @return 切换结果
     */
    public VearchAliasResponse switchAlias(VearchMetaInfo vearchMetaInfo, String dbName, String aliasName,
            String targetSpaceName, boolean createIfNotExists) {
        long startMs = System.currentTimeMillis();
        boolean success = false;
        try {
            if (StringUtils.isBlank(dbName) || StringUtils.isBlank(aliasName) || StringUtils.isBlank(targetSpaceName)) {
                LogUtil.warn("invalid params! dbName:{}, aliasName:{}, targetSpaceName:{}", dbName, aliasName,
                        targetSpaceName);
                return VearchAliasResponse.failed("invalid params");
            }

            if (Objects.isNull(vearchMetaInfo)) {
                LogUtil.warn("not find vearchMetaInfo! dbName:{}, aliasName:{}", dbName, aliasName);
                return VearchAliasResponse.failed("vearchMetaInfo not found");
            }

            // 如果需要自动创建，先检查目标 space 是否存在
            if (createIfNotExists) {
                VearchSpaceInfo targetSpace = getSpaceSchema(dbName, targetSpaceName, vearchMetaInfo);
                if (targetSpace == null) {
                    LogUtil.info("target space not exists, will create it. dbName:{}, targetSpaceName:{}", dbName,
                            targetSpaceName);

                    // 获取当前别名指向的 space schema 作为模板
                    VearchSpaceInfo currentSpace = getSpaceSchemaByAlias(vearchMetaInfo, aliasName);
                    if (currentSpace == null) {
                        LogUtil.warn("cannot get current space schema for template. dbName:{}, aliasName:{}", dbName,
                                aliasName);
                        return VearchAliasResponse.failed("cannot get current space schema for template");
                    }

                    // 从当前 space 转换 schema，修改为新的 space 名称
                    VearchSpaceSchema newSpaceSchema = VearchSpaceSchema.fromSpaceInfo(currentSpace);
                    newSpaceSchema.setName(targetSpaceName);

                    // 创建新 space
                    VearchCreateSpaceResponse createResult = createSpace(dbName, newSpaceSchema, vearchMetaInfo);
                    if (createResult == null) {
                        LogUtil.warn("failed to create target space. dbName:{}, targetSpaceName:{}", dbName,
                                targetSpaceName);
                        return VearchAliasResponse.failed("failed to create target space");
                    }

                    LogUtil.info("target space created successfully. dbName:{}, targetSpaceName:{}, spaceId:{}", dbName,
                            targetSpaceName, createResult.getId());
                }
                else {
                    LogUtil.info("target space already exists. dbName:{}, targetSpaceName:{}", dbName, targetSpaceName);
                }
            }

            HttpConfig httpConfig = vearchMetaInfo.getHttpConfig();
            // 构建 URL: /alias/{alias_name}/dbs/{db_name}/spaces/{space_name}
            String url = String.format("%s/alias/%s/dbs/%s/spaces/%s", httpConfig.getUrl(), aliasName, dbName,
                    targetSpaceName);

            // 构建请求体
            String jsonBody = "{}";

            OkHttpClient client = DongHttp.okHttp()
                .custom()
                .callTimeout(httpConfig.getCallTimeoutMs(), TimeUnit.MILLISECONDS)
                .readTimeout(httpConfig.getReadTimeoutMs(), TimeUnit.MILLISECONDS)
                .connectTimeout(httpConfig.getConnTimeoutMs(), TimeUnit.MILLISECONDS)
                .build();

            // 使用 PUT 方法
            Map<String, String> headers = buildHeaders(vearchMetaInfo, httpConfig);
            HttpResponse response = HttpUtil.httpPostCallInternal(client, url, HttpUtil.HttpMethod.PUT, jsonBody,
                    headers);

            if (Objects.isNull(response) || !response.isSuccessful()) {
                LogUtil.warn(
                        "switch alias failed! dbName:{}, aliasName:{}, targetSpaceName:{}, createIfNotExists:{}, response:{}",
                        dbName, aliasName, targetSpaceName, createIfNotExists, response);
                return VearchAliasResponse.failed("http request failed");
            }

            // 解析响应
            VearchResponseDTO<VearchAliasResponse.AliasData> vearchRsp = JSON.parseObject(response.getBody(),
                    new TypeReference<VearchResponseDTO<VearchAliasResponse.AliasData>>() {
                    });

            if (Objects.isNull(vearchRsp) || vearchRsp.getCode() != 0) {
                LogUtil.warn("Failed to switch alias, response: {}", vearchRsp);
                return VearchAliasResponse.failed("vearch response code error");
            }

            LogUtil.info(
                    "switch alias success! dbName:{}, aliasName:{}, targetSpaceName:{}, createIfNotExists:{}, requestId:{}",
                    dbName, aliasName, targetSpaceName, createIfNotExists, vearchRsp.getRequestId());
            success = true;
            return VearchAliasResponse.success(vearchRsp.getData(), vearchRsp.getRequestId());

        }
        catch (Exception e) {
            LogUtil.warn("Failed to switch alias, dbName:{}, aliasName:{}, targetSpaceName:{}, createIfNotExists:{}",
                    dbName, aliasName, targetSpaceName, createIfNotExists, e);
            return VearchAliasResponse.failed("exception: " + e.getMessage());
        }
        finally {
            reportMonitor("switchAlias", dbName, targetSpaceName, success, System.currentTimeMillis() - startMs);
        }
    }

    /**
     * 切换别名（默认不创建新空间）
     * @param dbName 数据库名称
     * @param aliasName 别名
     * @param targetSpaceName 目标 space 名称
     * @return 切换结果
     */
    public VearchAliasResponse switchAlias(VearchMetaInfo vearchMetaInfo, String dbName, String aliasName,
            String targetSpaceName) {
        return switchAlias(vearchMetaInfo, dbName, aliasName, targetSpaceName, false);
    }

    /**
     * 查询 Space Schema 信息 可以使用别名或 space 名称查询
     * @param dbName 数据库名称
     * @param spaceOrAlias 空间名称或别名
     * @param vearchMetaInfo Vearch元数据信息，为null时自动获取
     * @return Space 信息，失败返回 null
     */
    public VearchSpaceInfo getSpaceSchema(String dbName, String spaceOrAlias, VearchMetaInfo vearchMetaInfo) {
        long startMs = System.currentTimeMillis();
        boolean success = false;
        try {
            if (StringUtils.isBlank(dbName) || StringUtils.isBlank(spaceOrAlias)) {
                LogUtil.warn("invalid params! dbName:{}, spaceOrAlias:{}", dbName, spaceOrAlias);
                return null;
            }

            if (vearchMetaInfo == null) {
                LogUtil.warn("vearchMetaInfo is null! dbName:{}, spaceOrAlias:{}", dbName, spaceOrAlias);
                return null;
            }

            HttpConfig httpConfig = vearchMetaInfo.getHttpConfig();
            // 构建 URL: /dbs/{db_name}/spaces/{space_or_alias}
            String url = String.format("%s/dbs/%s/spaces/%s", httpConfig.getUrl(), dbName, spaceOrAlias);

            OkHttpClient client = DongHttp.okHttp()
                .custom()
                .callTimeout(httpConfig.getCallTimeoutMs(), TimeUnit.MILLISECONDS)
                .readTimeout(httpConfig.getReadTimeoutMs(), TimeUnit.MILLISECONDS)
                .connectTimeout(httpConfig.getConnTimeoutMs(), TimeUnit.MILLISECONDS)
                .build();

            // 使用 GET 方法
            Map<String, String> headers = buildHeaders(vearchMetaInfo, httpConfig);
            HttpResponse response = HttpUtil.httpPostCallInternal(client, url, HttpUtil.HttpMethod.GET, null, headers);

            if (Objects.isNull(response) || !response.isSuccessful()) {
                LogUtil.warn("get space schema failed! dbName:{}, spaceOrAlias:{}, response:{}", dbName, spaceOrAlias,
                        response);
                return null;
            }

            // 解析响应
            VearchResponseDTO<VearchSpaceInfo> vearchRsp = JSON.parseObject(response.getBody(),
                    new TypeReference<VearchResponseDTO<VearchSpaceInfo>>() {
                    });

            if (Objects.isNull(vearchRsp) || vearchRsp.getCode() != 0) {
                LogUtil.warn("Failed to get space schema, response: {}", vearchRsp);
                return null;
            }

            LogUtil.info("get space schema success! dbName:{}, spaceOrAlias:{}, docNum:{}, status:{}", dbName,
                    spaceOrAlias, vearchRsp.getData().getDocNum(), vearchRsp.getData().getStatus());
            success = true;
            return vearchRsp.getData();

        }
        catch (Exception e) {
            LogUtil.warn("Failed to get space schema, dbName:{}, spaceOrAlias:{}", dbName, spaceOrAlias, e);
            return null;
        }
        finally {
            reportMonitor("getSpaceSchema", dbName, spaceOrAlias, success, System.currentTimeMillis() - startMs);
        }
    }

    /**
     * 创建 Space
     * @param dbName 数据库名称
     * @param spaceSchema Space Schema 配置
     * @param vearchMetaInfo Vearch元数据信息，为null时自动获取
     * @return 创建结果，失败返回 null
     */
    public VearchCreateSpaceResponse createSpace(String dbName, VearchSpaceSchema spaceSchema,
            VearchMetaInfo vearchMetaInfo) {
        long startMs = System.currentTimeMillis();
        boolean success = false;
        try {
            if (StringUtils.isBlank(dbName) || spaceSchema == null || StringUtils.isBlank(spaceSchema.getName())) {
                LogUtil.warn("invalid params! dbName:{}, spaceSchema:{}", dbName, spaceSchema);
                return null;
            }

            if (vearchMetaInfo == null) {
                LogUtil.warn("vearchMetaInfo is null! dbName:{}, spaceName:{}", dbName, spaceSchema.getName());
                return null;
            }

            HttpConfig httpConfig = vearchMetaInfo.getHttpConfig();
            // 构建 URL: /dbs/{db_name}/spaces
            String url = String.format("%s/dbs/%s/spaces", httpConfig.getUrl(), dbName);

            // 构建请求体
            String jsonBody = JSON.toJSONString(spaceSchema);

            OkHttpClient client = DongHttp.okHttp()
                .custom()
                .callTimeout(httpConfig.getCallTimeoutMs(), TimeUnit.MILLISECONDS)
                .readTimeout(httpConfig.getReadTimeoutMs(), TimeUnit.MILLISECONDS)
                .connectTimeout(httpConfig.getConnTimeoutMs(), TimeUnit.MILLISECONDS)
                .build();

            // 使用 POST 方法
            Map<String, String> headers = buildHeaders(vearchMetaInfo, httpConfig);
            HttpResponse response = HttpUtil.httpPostCallInternal(client, url, HttpUtil.HttpMethod.POST, jsonBody,
                    headers);

            if (Objects.isNull(response) || !response.isSuccessful()) {
                LogUtil.warn("create space failed! dbName:{}, spaceName:{}, response:{}", dbName, spaceSchema.getName(),
                        response);
                return null;
            }

            // 解析响应
            VearchResponseDTO<VearchCreateSpaceResponse> vearchRsp = JSON.parseObject(response.getBody(),
                    new TypeReference<VearchResponseDTO<VearchCreateSpaceResponse>>() {
                    });

            if (Objects.isNull(vearchRsp) || vearchRsp.getCode() != 0) {
                LogUtil.warn("Failed to create space, response: {}", vearchRsp);
                return null;
            }

            LogUtil.info("create space success! dbName:{}, spaceName:{}, spaceId:{}, partitionNum:{}, replicaNum:{}",
                    dbName, spaceSchema.getName(), vearchRsp.getData().getId(), vearchRsp.getData().getPartitionNum(),
                    vearchRsp.getData().getReplicaNum());
            success = true;
            return vearchRsp.getData();

        }
        catch (Exception e) {
            LogUtil.warn("Failed to create space, dbName:{}, spaceName:{}", dbName, spaceSchema.getName(), e);
            return null;
        }
        finally {
            reportMonitor("createSpace", dbName, spaceSchema != null ? spaceSchema.getName() : null, success,
                    System.currentTimeMillis() - startMs);
        }
    }

    /**
     * 删除 Space
     * @param httpConfig HTTP 配置
     * @param dbName 数据库名称
     * @param spaceName Space 名称
     * @return 删除是否成功
     */
    public boolean deleteSpace(VearchMetaInfo deleteVearchMetaInfo, HttpConfig httpConfig, String dbName,
            String spaceName) {
        long startMs = System.currentTimeMillis();
        boolean success = false;
        try {
            if (httpConfig == null || StringUtils.isBlank(dbName) || StringUtils.isBlank(spaceName)) {
                LogUtil.warn("invalid params! httpConfig:{}, dbName:{}, spaceName:{}", httpConfig, dbName, spaceName);
                return false;
            }

            // 构建 URL: /dbs/{db_name}/spaces/{space_name}
            String url = String.format("%s/dbs/%s/spaces/%s", httpConfig.getUrl(), dbName, spaceName);

            OkHttpClient client = DongHttp.okHttp()
                .custom()
                .callTimeout(httpConfig.getCallTimeoutMs(), TimeUnit.MILLISECONDS)
                .readTimeout(httpConfig.getReadTimeoutMs(), TimeUnit.MILLISECONDS)
                .connectTimeout(httpConfig.getConnTimeoutMs(), TimeUnit.MILLISECONDS)
                .build();

            // 使用 DELETE 方法
            // 注意：deleteSpace 方法接收的是 HttpConfig 参数，没有 VearchMetaInfo，需要从配置中获取
            Map<String, String> headers = buildHeaders(deleteVearchMetaInfo, httpConfig);
            HttpResponse response = HttpUtil.httpPostCallInternal(client, url, HttpUtil.HttpMethod.DELETE, null,
                    headers);

            if (Objects.isNull(response) || !response.isSuccessful()) {
                LogUtil.warn("delete space failed! dbName:{}, spaceName:{}, response:{}", dbName, spaceName, response);
                return false;
            }

            // 解析响应
            VearchResponseDTO<Object> vearchRsp = JSON.parseObject(response.getBody(),
                    new TypeReference<VearchResponseDTO<Object>>() {
                    });

            if (Objects.isNull(vearchRsp) || vearchRsp.getCode() != 0) {
                LogUtil.warn("Failed to delete space, response: {}", vearchRsp);
                return false;
            }

            LogUtil.info("delete space success! dbName:{}, spaceName:{}, requestId:{}", dbName, spaceName,
                    vearchRsp.getRequestId());
            success = true;
            return true;

        }
        catch (Exception e) {
            LogUtil.warn("Failed to delete space, dbName:{}, spaceName:{}", dbName, spaceName, e);
            return false;
        }
        finally {
            reportMonitor("deleteSpace", dbName, spaceName, success, System.currentTimeMillis() - startMs);
        }
    }

    /**
     * 根据别名获取真实表（space）信息
     *
     * 示例 URL： {baseUrl}/alias/{aliasName}
     *
     * 响应示例： { "code": 0, "request_id": "NTYxOTcxMW", "data": { "name":
     * "live_cover_image_emb_hnsw_alias", "db_name": "db", "space_name":
     * "live_cover_image_emb_hnsw_20260104" } }
     * @param vearchMetaInfo Vearch 元数据信息（已强制非空）
     * @param aliasName 别名名称
     * @return 别名映射信息（包含 dbName、spaceName），失败返回 null
     */
    public VearchAliasMapping getRealSpaceByAlias(VearchMetaInfo vearchMetaInfo, String aliasName) {
        long startMs = System.currentTimeMillis();
        boolean success = false;
        String dbName = vearchMetaInfo != null ? vearchMetaInfo.getDbName() : null;
        try {
            if (vearchMetaInfo == null || StringUtils.isBlank(aliasName)) {
                LogUtil.warn("invalid params! vearchMetaInfo:{}, aliasName:{}", vearchMetaInfo, aliasName);
                return null;
            }

            HttpConfig httpConfig = vearchMetaInfo.getHttpConfig();
            // 示例 URL: http://test-rec-arch.vearch.jd.local/alias/{alias}
            String url = String.format("%s/alias/%s", httpConfig.getUrl(), aliasName);

            OkHttpClient client = DongHttp.okHttp()
                .custom()
                .callTimeout(httpConfig.getCallTimeoutMs(), TimeUnit.MILLISECONDS)
                .readTimeout(httpConfig.getReadTimeoutMs(), TimeUnit.MILLISECONDS)
                .connectTimeout(httpConfig.getConnTimeoutMs(), TimeUnit.MILLISECONDS)
                .build();

            // 使用 GET 方法
            Map<String, String> headers = buildHeaders(vearchMetaInfo, httpConfig);
            HttpResponse response = HttpUtil.httpPostCallInternal(client, url, HttpUtil.HttpMethod.GET, null, headers);

            if (Objects.isNull(response) || !response.isSuccessful()) {
                LogUtil.warn("get alias mapping failed! dbName:{}, aliasName:{}, response:{}", dbName, aliasName,
                        response);
                return null;
            }

            // 解析响应，data 映射到 VearchAliasMapping
            VearchResponseDTO<VearchAliasMapping> vearchRsp = JSON.parseObject(response.getBody(),
                    new TypeReference<VearchResponseDTO<VearchAliasMapping>>() {
                    });

            if (Objects.isNull(vearchRsp) || vearchRsp.getCode() != 0) {
                LogUtil.warn("Failed to get alias mapping, response: {}", vearchRsp);
                return null;
            }

            VearchAliasMapping mapping = vearchRsp.getData();
            if (mapping == null) {
                LogUtil.warn("alias mapping data is null, dbName:{}, aliasName:{}", dbName, aliasName);
                return null;
            }

            LogUtil.info("get alias mapping success! aliasName:{}, dbName:{}, spaceName:{}", aliasName,
                    mapping.getDbName(), mapping.getSpaceName());
            success = true;
            return mapping;

        }
        catch (Exception e) {
            LogUtil.warn("Failed to get alias mapping, dbName:{}, aliasName:{}", dbName, aliasName, e);
            return null;
        }
        finally {
            reportMonitor("getRealSpaceByAlias", dbName, aliasName, success, System.currentTimeMillis() - startMs);
        }
    }

    /**
     * 通过别名获取对应表空间的表结构（Space Schema）
     *
     * 调用链： 1. 先通过 getRealSpaceByAlias 获取 alias 实际指向的 spaceName 2. 再通过
     * getSpaceSchema(dbName, spaceName, vearchMetaInfo) 获取表结构
     * @param vearchMetaInfo Vearch 元数据信息（必须非空，调用方已保证）
     * @param aliasName 别名名称，例如：live_cover_image_emb_hnsw_alias
     * @return 对应 space 的表结构 VearchSpaceInfo，失败返回 null
     */
    public VearchSpaceInfo getSpaceSchemaByAlias(VearchMetaInfo vearchMetaInfo, String aliasName) {
        long startMs = System.currentTimeMillis();
        boolean success = false;
        String dbName = vearchMetaInfo != null ? vearchMetaInfo.getDbName() : null;
        try {
            if (vearchMetaInfo == null || StringUtils.isBlank(aliasName)) {
                LogUtil.warn("invalid params! vearchMetaInfo:{}, aliasName:{}", vearchMetaInfo, aliasName);
                return null;
            }

            // 第一步：先通过别名查询真实的 dbName / spaceName
            VearchAliasMapping mapping = getRealSpaceByAlias(vearchMetaInfo, aliasName);
            if (mapping == null) {
                LogUtil.warn("alias mapping is null, aliasName:{}", aliasName);
                return null;
            }

            dbName = mapping.getDbName();
            String spaceName = mapping.getSpaceName();
            if (StringUtils.isBlank(dbName) || StringUtils.isBlank(spaceName)) {
                LogUtil.warn("alias mapping invalid, aliasName:{}, dbName:{}, spaceName:{}", aliasName, dbName,
                        spaceName);
                return null;
            }

            // 第二步：使用真实的 spaceName 查询表结构
            VearchSpaceInfo spaceInfo = getSpaceSchema(dbName, spaceName, vearchMetaInfo);
            if (spaceInfo == null) {
                LogUtil.warn("get space schema by alias failed, aliasName:{}, dbName:{}, spaceName:{}", aliasName,
                        dbName, spaceName);
                return null;
            }

            LogUtil.info("get space schema by alias success! aliasName:{}, dbName:{}, spaceName:{}", aliasName, dbName,
                    spaceName);
            success = true;
            return spaceInfo;
        }
        finally {
            reportMonitor("getSpaceSchemaByAlias", dbName, aliasName, success, System.currentTimeMillis() - startMs);
        }
    }

    /**
     * 根据文档ID列表查询文档
     * @param dbName 数据库名称
     * @param spaceName 空间名称
     * @param documentIds 文档ID列表
     * @return 文档列表，失败返回 null
     */
    public List<Doc> queryByIds(VearchMetaInfo vearchMetaInfo, String dbName, String spaceName,
            List<String> documentIds, boolean needVector) {
        long startMs = System.currentTimeMillis();
        boolean success = false;
        try {
            if (StringUtils.isBlank(dbName) || StringUtils.isBlank(spaceName) || CollectionUtils.isEmpty(documentIds)) {
                LogUtil.warn("invalid params! dbName:{}, spaceName:{}, documentIds:{}", dbName, spaceName, documentIds);
                return null;
            }

            if (Objects.isNull(vearchMetaInfo)) {
                LogUtil.warn("not find vearchMetaInfo! dbName:{}, spaceName:{}", dbName, spaceName);
                return null;
            }
            HttpConfig httpConfig = vearchMetaInfo.getHttpConfig();

            String url = String.format("%s/document/query", httpConfig.getUrl());

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("db_name", dbName);
            requestBody.put("space_name", spaceName);
            requestBody.put("document_ids", documentIds);
            requestBody.put("vector_value", needVector);
            requestBody.put("limit", documentIds.size());

            String jsonBody = JSON.toJSONString(requestBody);

            OkHttpClient client = DongHttp.okHttp()
                .custom()
                .callTimeout(httpConfig.getCallTimeoutMs(), TimeUnit.MILLISECONDS)
                .readTimeout(httpConfig.getReadTimeoutMs(), TimeUnit.MILLISECONDS)
                .connectTimeout(httpConfig.getConnTimeoutMs(), TimeUnit.MILLISECONDS)
                .build();

            HttpResponse response = HttpUtil.httpPostCallInternal(client, url, HttpUtil.HttpMethod.POST, jsonBody,
                    httpConfig.getHeaders());

            if (Objects.isNull(response) || !response.isSuccessful()) {
                LogUtil.warn("queryByIds failed! dbName:{}, spaceName:{}, documentIds:{}, response:{}", dbName,
                        spaceName, documentIds, response);
                return null;
            }

            VearchResponseDTO<VearchResponseDTO.QueryData> vearchRsp = JSON.parseObject(response.getBody(),
                    new TypeReference<VearchResponseDTO<VearchResponseDTO.QueryData>>() {
                    });

            if (Objects.isNull(vearchRsp) || vearchRsp.getCode() != 0) {
                LogUtil.warn("Failed to queryByIds, response: {}", vearchRsp);
                return null;
            }

            List<Doc> results = new ArrayList<>();
            VearchResponseDTO.QueryData queryResult = vearchRsp.getData();
            if (queryResult != null && queryResult.getDocuments() != null) {
                for (Map<String, Object> document : queryResult.getDocuments()) {
                    if (MapUtils.isNotEmpty(document)) {
                        results.add(new Doc(document));
                    }
                }
            }
            success = true;
            return results;

        }
        catch (Exception e) {
            LogUtil.warn("Failed to queryByIds, dbName:{}, spaceName:{}, documentIds:{}", dbName, spaceName,
                    documentIds, e);
            return null;
        }
        finally {
            reportMonitor("queryByIds", dbName, spaceName, success, System.currentTimeMillis() - startMs);
        }
    }

    /**
     * 根据文档ID获取指定文档
     * @param dbName 数据库名称
     * @param spaceName 空间名称
     * @param documentId 文档ID
     * @return 文档数据（Map格式），如果不存在返回null
     */
    public Map<String, Object> getByDocumentIdV1(VearchMetaInfo vearchMetaInfo, String dbName, String spaceName,
            String documentId) {
        long startMs = System.currentTimeMillis();
        boolean success = false;
        try {
            if (StringUtils.isBlank(dbName) || StringUtils.isBlank(spaceName) || StringUtils.isBlank(documentId)) {
                LogUtil.warn("invalid params! dbName:{}, spaceName:{}, documentId:{}", dbName, spaceName, documentId);
                return null;
            }

            if (Objects.isNull(vearchMetaInfo)) {
                LogUtil.warn("not find vearchMetaInfo! dbName:{}, spaceName:{}", dbName, spaceName);
                return null;
            }

            HttpConfig httpConfig = vearchMetaInfo.getHttpConfig();
            String url = String.format("%s/document/query", httpConfig.getUrl());

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("db_name", dbName);
            requestBody.put("space_name", spaceName);
            requestBody.put("document_ids", Collections.singletonList(documentId));
            requestBody.put("vector_value", true);
            requestBody.put("limit", 1);

            String jsonBody = JSON.toJSONString(requestBody);

            OkHttpClient client = DongHttp.okHttp()
                .custom()
                .callTimeout(httpConfig.getCallTimeoutMs(), TimeUnit.MILLISECONDS)
                .readTimeout(httpConfig.getReadTimeoutMs(), TimeUnit.MILLISECONDS)
                .connectTimeout(httpConfig.getConnTimeoutMs(), TimeUnit.MILLISECONDS)
                .build();

            Map<String, String> headers = buildHeaders(vearchMetaInfo, httpConfig);
            HttpResponse response = HttpUtil.httpPostCallInternal(client, url, HttpUtil.HttpMethod.POST, jsonBody,
                    headers);

            if (Objects.isNull(response) || !response.isSuccessful()) {
                LogUtil.warn("get document by ID failed! dbName:{}, spaceName:{}, documentId:{}, response:{}", dbName,
                        spaceName, documentId, response);
                return null;
            }

            VearchResponseDTO<VearchResponseDTO.QueryData> vearchRsp = JSON.parseObject(response.getBody(),
                    new TypeReference<VearchResponseDTO<VearchResponseDTO.QueryData>>() {
                    });

            if (Objects.isNull(vearchRsp) || vearchRsp.getCode() != 0) {
                LogUtil.warn("Failed to get document by ID, response: {}", vearchRsp);
                return null;
            }

            VearchResponseDTO.QueryData queryResult = vearchRsp.getData();
            if (queryResult != null && queryResult.getDocuments() != null && !queryResult.getDocuments().isEmpty()) {
                Map<String, Object> document = queryResult.getDocuments().get(0);
                if (document != null && !document.isEmpty()) {
                    LogUtil.info("get document by ID success! dbName:{}, spaceName:{}, documentId:{}", dbName,
                            spaceName, documentId);
                    success = true;
                    return document;
                }
            }

            LogUtil.warn("document not found! dbName:{}, spaceName:{}, documentId:{}", dbName, spaceName, documentId);
            return null;

        }
        catch (Exception e) {
            LogUtil.warn("Failed to get document by ID, dbName:{}, spaceName:{}, documentId:{}", dbName, spaceName,
                    documentId, e);
            return null;
        }
        finally {
            reportMonitor("getByDocumentIdV1", dbName, spaceName, success, System.currentTimeMillis() - startMs);
        }
    }

}
