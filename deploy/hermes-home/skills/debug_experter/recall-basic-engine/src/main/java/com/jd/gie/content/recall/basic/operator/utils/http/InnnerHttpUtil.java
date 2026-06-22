package com.jd.gie.content.recall.basic.operator.utils.http;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;
import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.model.RetryConfig;
import cyclops.control.Option;
import io.vavr.Function3;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.apache.commons.lang3.StringUtils;

import java.io.IOException;
import java.net.URL;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Slf4j
public class InnnerHttpUtil {

    @AllArgsConstructor
    @Getter
    public enum HttpCode {

        SUCCESS("成功"), TIMEOUT("超时"), SERVER_ERROR("服务端错误"), CLIENT_ERROR("客户端错误"), OTHER_ERROR("其他错误")

        ;

        private String desc;

    }

    /**
     * @param client
     * @param url
     * @param jsonBody
     * @param headers
     * @param retryInfo
     * @param retryPredicate
     * @return Function3<HttpCode, Integer, R, Boolean> httpEnumCode http原始状态吗 业务接口返回值
     * @param <R>
     */
    public static <R> R httpPostCall(final OkHttpClient client, String url, String jsonBody,
            Map<String, String> headers, RetryConfig retryInfo, TypeReference<R> typeRef,
            Function3<HttpCode, Integer, R, Boolean> retryPredicate) {
        // 创建请求体
        RequestBody requestBody = RequestBody.create(jsonBody, MediaType.parse("application/json; charset=utf-8"));

        // 构建请求
        Request.Builder requestBuilder = new Request.Builder().url(url) // 替换为实际接口地址
            .post(requestBody)
            .addHeader("Accept", "application/json");

        for (Map.Entry<String, String> entry : Option.ofNullable(headers).orElse(Maps.newHashMap()).entrySet()) {
            requestBuilder.addHeader(entry.getKey(), entry.getValue());
        }
        R rsp = null;
        int retryCnt = Optional.ofNullable(retryInfo).map(RetryConfig::getMaxRetryTimes).orElse(0);
        long intervalMs = Optional.ofNullable(retryInfo).map(RetryConfig::getRetryIntervalMs).orElse(300L);
        for (int idx = 0; idx <= retryCnt; idx++) {
            rsp = null;
            HttpCode httpCode = HttpCode.SUCCESS;
            Integer httpStatusCode = 0;
            try (Response response = client.newCall(requestBuilder.build()).execute()) {
                httpStatusCode = response.code();
                if (!response.isSuccessful()) {
                    log.warn("call http fail! url:{} httpStatus:{} rsp:{}", url, response.code(),
                            response.body().string());
                    if (5 == response.code() / 100) {
                        httpCode = HttpCode.SERVER_ERROR;
                    }
                    else if (4 == response.code() / 100) {
                        httpCode = HttpCode.CLIENT_ERROR;
                    }
                    else {
                        httpCode = HttpCode.OTHER_ERROR;
                    }
                }
                else {
                    String rspBody = response.body().string();
                    rsp = JSON.parseObject(rspBody, typeRef.getType());
                }
            }
            catch (IOException exception) {
                log.warn("httpPostCall io error. url:{}", url, exception);
                httpCode = HttpCode.TIMEOUT;
            }
            // 是否需要重试
            if (Objects.isNull(retryPredicate) || !retryPredicate.apply(httpCode, httpStatusCode, rsp)) {
                return rsp;
            }
            try {
                Thread.sleep(intervalMs);
            }
            catch (InterruptedException ignored) {
            }
        }
        return rsp;
    }

    public static String replaceDomainIfMapped(String originalUrl, final Map<String, String> domainMapping,
            boolean useHttp) {
        try {
            URL url = new URL(originalUrl);
            String originalHost = url.getHost(); // 获取原始域名

            // 检查原始域名是否在映射表中
            if (StringUtils.isNotBlank(domainMapping.get(originalHost))) {
                String newDomain = domainMapping.get(originalHost);

                // 重构 URL：保持原协议、端口、路径、查询参数和片段，只替换主机名
                URL newUrl = new URL(useHttp ? "http" : url.getProtocol(), newDomain, url.getPort(), url.getFile());
                return newUrl.toString();
            }
        }
        catch (Exception e) {
            log.warn("解析url失败 url:{}", originalUrl, e);
            return null;
        }

        // 如果原域名不在映射表中，返回原始 URL
        return originalUrl;
    }

}
