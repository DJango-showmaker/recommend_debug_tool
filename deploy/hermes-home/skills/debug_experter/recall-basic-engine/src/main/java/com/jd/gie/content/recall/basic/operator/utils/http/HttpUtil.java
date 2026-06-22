package com.jd.gie.content.recall.basic.operator.utils.http;

import com.jd.component.http.DongHttp;
import com.jd.gie.content.recall.basic.constants.Constants;
import com.jd.gie.content.recall.basic.model.HttpConfig;
import com.jd.gie.content.recall.basic.operator.utils.DongRegistryManager;
import com.jd.gie.content.recall.basic.operator.utils.RecallMonitorUtils;
import com.jd.gie.content.recall.basic.operator.utils.bizexception.RetryException;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.registry.client.model.ServiceItem;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;

import java.io.IOException;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * HTTP 工具类 支持传统 URL 模式和 DongRegistry 服务发现模式
 *
 * @author pzl
 */
@Slf4j
public class HttpUtil {

    /**
     * HTTP 方法枚举
     */
    public enum HttpMethod {

        GET, POST, PUT, DELETE, PATCH, HEAD, OPTIONS

    }

    public static final int clientCallTimeoutHttpStatus = 499;

    private static final MediaType JSON_MEDIA_TYPE = MediaType.parse("application/json; charset=utf-8");

    private static final int LOG_BODY_MAX_LENGTH = 2000;

    private static final String HTTP_REQUEST_UMP_KEY = "recall.basic.http.downstream.request";

    private static final String UNKNOWN_TAG_VALUE = "unknown";

    private static volatile OkHttpClient sharedOkHttpClient;

    /**
     * 通用 HTTP 调用 支持两种模式： 1. 传统模式：使用固定 URL（enableRegistry=false 或未配置） 2. DongRegistry
     * 模式：通过服务发现获取 IP 列表并轮询（enableRegistry=true）
     * @param client OkHttpClient
     * @param httpConfig HTTP 配置
     * @param method HTTP 方法（GET/POST/PUT/DELETE等）
     * @param jsonBody 请求体（GET/DELETE 可为 null）
     * @param headers 请求头
     * @return HTTP 响应
     * @throws RetryException 重试异常
     */
    public static HttpResponse httpCall(OkHttpClient client, HttpConfig httpConfig, HttpMethod method, String jsonBody,
            Map<String, String> headers) throws RetryException {
        if (httpConfig == null) {
            throw new IllegalArgumentException("httpConfig must not be null");
        }
        if (method == null) {
            throw new IllegalArgumentException("method must not be null");
        }
        String url;

        // 根据 enableRegistry 决定 URL 来源：域名 vs IP+Port
        if (Boolean.TRUE.equals(httpConfig.getEnableRegistry())) {
            // DongRegistry 模式：通过服务发现获取 IP+Port，构建 URL

            // 校验必填字段
            if (httpConfig.getRegistryAlias() == null || httpConfig.getRegistryAlias().trim().isEmpty()) {
                throw new IllegalArgumentException("registryAlias must not be blank when enableRegistry=true");
            }
            if (httpConfig.getRegistryPath() == null || httpConfig.getRegistryPath().trim().isEmpty()) {
                throw new IllegalArgumentException("registryPath must not be blank when enableRegistry=true");
            }

            try {
                // 1. 通过 DongRegistryManager 轮询选择一个服务实例
                ServiceItem serviceItem = DongRegistryManager.selectServiceItem(httpConfig.getRegistryAlias());

                // 2. 构建完整 URL (IP+Port 方式)
                url = DongRegistryManager.buildUrl(serviceItem, httpConfig.getRegistryPath());

                log.debug("DongRegistry 选择服务实例: alias={}, url={}", httpConfig.getRegistryAlias(), url);

            }
            catch (IllegalStateException e) {
                // 服务实例不可用
                log.error("DongRegistry 服务发现失败: alias={}, error={}", httpConfig.getRegistryAlias(), e.getMessage());
                throw new RetryException("DongRegistry 服务发现失败: " + e.getMessage());
            }
            catch (Exception e) {
                log.error("DongRegistry HTTP 调用失败: alias={}, path={}", httpConfig.getRegistryAlias(),
                        httpConfig.getRegistryPath(), e);
                throw new RetryException("DongRegistry HTTP 调用失败: " + e.getMessage());
            }

        }
        else {
            // 传统模式：使用配置的固定 URL (域名方式)
            url = httpConfig.getUrl();
            if (url == null || url.trim().isEmpty()) {
                throw new IllegalArgumentException("HttpConfig.url must not be blank when enableRegistry=false");
            }

            log.debug("使用传统 URL: {}", url);
        }

        OkHttpClient effectiveClient = buildClient(client, httpConfig);

        return httpPostCallInternal(effectiveClient, url, method, jsonBody, headers);
    }

    private static OkHttpClient buildClient(OkHttpClient client, HttpConfig httpConfig) {
        OkHttpClient.Builder builder = (client == null ? sharedOkHttpClient() : client).newBuilder();
        setTimeout(builder, TimeoutType.CONNECT, httpConfig.getConnTimeoutMs());
        setTimeout(builder, TimeoutType.READ, httpConfig.getReadTimeoutMs());
        setTimeout(builder, TimeoutType.CALL, httpConfig.getCallTimeoutMs());
        return builder.build();
    }

    public static OkHttpClient sharedOkHttpClient() {
        OkHttpClient client = sharedOkHttpClient;
        if (client == null) {
            synchronized (HttpUtil.class) {
                client = sharedOkHttpClient;
                if (client == null) {
                    client = DongHttp.okHttp().custom().build();
                    sharedOkHttpClient = client;
                }
            }
        }
        return client;
    }

    private static void setTimeout(OkHttpClient.Builder builder, TimeoutType timeoutType, Integer timeoutMs) {
        if (timeoutMs == null || timeoutMs <= 0) {
            return;
        }
        switch (timeoutType) {
            case CONNECT:
                builder.connectTimeout(timeoutMs, TimeUnit.MILLISECONDS);
                break;
            case READ:
                builder.readTimeout(timeoutMs, TimeUnit.MILLISECONDS);
                break;
            case CALL:
                builder.callTimeout(timeoutMs, TimeUnit.MILLISECONDS);
                break;
            default:
                throw new IllegalArgumentException("Unsupported timeout type: " + timeoutType);
        }
    }

    private enum TimeoutType {

        CONNECT, READ, CALL

    }

    /**
     * HTTP POST 调用（保持向后兼容） 支持两种模式： 1. 传统模式：使用固定 URL（enableRegistry=false 或未配置） 2.
     * DongRegistry 模式：通过服务发现获取 IP 列表并轮询（enableRegistry=true）
     * @param client OkHttpClient
     * @param httpConfig HTTP 配置
     * @param jsonBody 请求体
     * @param headers 请求头
     * @return HTTP 响应
     * @throws RetryException 重试异常
     */
    public static HttpResponse httpPostCall(OkHttpClient client, HttpConfig httpConfig, String jsonBody,
            Map<String, String> headers) throws RetryException {
        return httpCall(client, httpConfig, HttpMethod.POST, jsonBody, headers);
    }

    /**
     * 内部通用 HTTP 调用方法
     * @param client OkHttpClient（已配置超时）
     * @param url 完整 URL
     * @param method HTTP 方法
     * @param jsonBody 请求体
     * @param headers 请求头
     * @return HTTP 响应
     * @throws RetryException 重试异常
     */
    public static HttpResponse httpPostCallInternal(final OkHttpClient client, String url, HttpMethod method,
            String jsonBody, Map<String, String> headers) throws RetryException {
        if (client == null) {
            throw new IllegalArgumentException("OkHttpClient must not be null");
        }
        if (url == null || url.trim().isEmpty()) {
            throw new IllegalArgumentException("url must not be blank");
        }
        HttpMethod effectiveMethod = method == null ? HttpMethod.POST : method;
        String requestBodyPayload = jsonBody == null ? "" : jsonBody;
        Request request = buildRequest(url, effectiveMethod, jsonBody, requestBodyPayload, headers);

        long startNano = System.nanoTime();
        boolean success = false;
        boolean isTimeout = false;
        boolean reportFault = false;
        MethodExecutionWatcher watcher = getHttpRequestWatcher();
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            String responseBody = null;
            if (body != null) {
                responseBody = body.string();
            }
            long costMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNano);

            if (!response.isSuccessful()) {
                reportFault = true;
                log.warn("call http fail! method:{} url:{} httpStatus:{} costMs:{} requestBody:{} responseBody:{}",
                        effectiveMethod, url, response.code(), costMs, truncateBodyForLog(requestBodyPayload),
                        truncateBodyForLog(responseBody));
                return new HttpResponse(response.code(), responseBody);
            }
            success = true;

            if (responseBody == null) {
                log.warn("call http success but body is null, method:{} url:{} costMs:{}", effectiveMethod, url,
                        costMs);
                return new HttpResponse(response.code(), null);
            }
            return new HttpResponse(response.code(), responseBody);
        }
        catch (IOException exception) {
            log.warn("httpCall io error(timeout). method:{} url:{} requestPin:{}", effectiveMethod, url,
                    ContextUtils.getUserPin(), exception);
            isTimeout = true;
            reportFault = true;
            return new HttpResponse(clientCallTimeoutHttpStatus, null);
        }
        catch (RetryException retryException) {
            reportFault = true;
            throw retryException;
        }
        catch (Exception e) {
            long costMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNano);
            log.warn("httpCall error method:{} url:{} costMs:{} requestBody:{} message:{}", effectiveMethod, url,
                    costMs, truncateBodyForLog(requestBodyPayload), e.getMessage());
            reportFault = true;
            throw new RetryException(e.getMessage());
        }
        finally {
            long costMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNano);
            if (log.isInfoEnabled()) {
                log.info("call http. result:{} method:{} url:{} costMs:{} isTimeout:{}", success ? "success" : "fail",
                        effectiveMethod, url, costMs, isTimeout);
            }
            if (reportFault) {
                MertricProvider.faultWatcher(watcher);
            }
            MertricProvider.closeWatcher(watcher);
        }
    }

    private static Request buildRequest(String url, HttpMethod method, String jsonBody, String requestBodyPayload,
            Map<String, String> headers) {
        Request.Builder requestBuilder = new Request.Builder().url(url).addHeader("Accept", "application/json");
        applyMethod(requestBuilder, method, jsonBody, requestBodyPayload);
        Map<String, String> headerMap = headers == null ? Collections.emptyMap() : headers;
        for (Map.Entry<String, String> entry : headerMap.entrySet()) {
            requestBuilder.addHeader(entry.getKey(), entry.getValue());
        }
        return requestBuilder.build();
    }

    private static void applyMethod(Request.Builder requestBuilder, HttpMethod method, String jsonBody,
            String requestBodyPayload) {
        switch (method) {
            case GET:
                requestBuilder.get();
                break;
            case POST:
                requestBuilder.post(RequestBody.create(requestBodyPayload, JSON_MEDIA_TYPE));
                break;
            case PUT:
                requestBuilder.put(RequestBody.create(requestBodyPayload, JSON_MEDIA_TYPE));
                break;
            case DELETE:
                if (jsonBody != null && !jsonBody.isEmpty()) {
                    requestBuilder.delete(RequestBody.create(requestBodyPayload, JSON_MEDIA_TYPE));
                }
                else {
                    requestBuilder.delete();
                }
                break;
            case PATCH:
                requestBuilder.patch(RequestBody.create(requestBodyPayload, JSON_MEDIA_TYPE));
                break;
            case HEAD:
                requestBuilder.head();
                break;
            case OPTIONS:
                requestBuilder.method("OPTIONS", null);
                break;
            default:
                throw new IllegalArgumentException("Unsupported HTTP method: " + method);
        }
    }

    private static MethodExecutionWatcher getHttpRequestWatcher() {
        try {
            String bizId = currentBizId();
            String nodeId = currentNodeId();
            return MertricProvider.getWatcher(RecallMonitorUtils.getEnvUmpKey(HTTP_REQUEST_UMP_KEY), bizId,
                    MetricTag.of("nodeId", nodeId));
        }
        catch (Exception e) {
            log.debug("init http request watcher failed", e);
            return null;
        }
    }

    private static String currentBizId() {
        Object bizId = ContextUtils.get(Constants.BIZ_ID);
        if (bizId == null) {
            bizId = ContextUtils.getGraphId();
        }
        return Objects.toString(bizId, UNKNOWN_TAG_VALUE);
    }

    private static String currentNodeId() {
        return Objects.toString(ContextUtils.getNodeId(), UNKNOWN_TAG_VALUE);
    }

    private static String truncateBodyForLog(String body) {
        if (body == null) {
            return null;
        }
        if (body.length() <= LOG_BODY_MAX_LENGTH) {
            return body;
        }
        return body.substring(0, LOG_BODY_MAX_LENGTH) + "...(truncated)";
    }

    public static HttpResponse httpPostCallWithCache(final OkHttpClient client, HttpConfig httpConfig, String jsonBody,
            Map<String, String> headers) throws RetryException {
        return httpPostCall(client, httpConfig, jsonBody, headers);
    }

}
