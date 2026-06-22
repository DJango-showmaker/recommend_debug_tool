package com.jd.gie.content.recall.basic.operator.utils.http;

import com.google.common.collect.Maps;
import com.jd.gie.framework.common.util.MapUtils;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.function.Supplier;

@Getter
@AllArgsConstructor
@Slf4j
public class MultiCallUtils {

    @AllArgsConstructor
    public static enum Errcode {

        SUCCESS(0), FAIL(-1), PARAM_ERROR(-2), TIMEOUT(-3),;

        public final int code;

    }

    @AllArgsConstructor
    @NoArgsConstructor
    @Getter
    @Setter
    public static class Response {

        private int errcode;

        private Map<String, Object> data;

        public <T> T getValue(String key, T defaultValue) {
            if (Objects.isNull(data)) {
                return null;
            }
            return (T) data.getOrDefault(key, defaultValue);
        }

    }

    @AllArgsConstructor
    @Getter
    @Setter
    public static class Request {

        private int timeout;

        private String monitorKey;

        private ExecutorService executorService;

        // serverKey, ayscFunction
        private Map<String, Supplier<Object>> remoteCallFunctorMap;

    }

    public static Response call(Request request) {
        Response res = new Response(Errcode.FAIL.code, Maps.newHashMap());
        try {
            if (Objects.isNull(request) || request.timeout <= 0) {
                res.setErrcode(Errcode.PARAM_ERROR.code);
                return res;
            }
            if (MapUtils.isEmpty(request.remoteCallFunctorMap)) {
                res.setErrcode(Errcode.SUCCESS.code);
                return res;
            }
            Map<String, CompletableFuture<Object>> completableFutureMap = Maps.newHashMap();
            for (Map.Entry<String, Supplier<Object>> entry : request.getRemoteCallFunctorMap().entrySet()) {
                CompletableFuture<Object> future = CompletableFuture.supplyAsync(() -> {
                    try {
                        return entry.getValue().get();
                    }
                    catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }, request.executorService);
                future.handle((result, ex) -> {
                    if (Objects.nonNull(ex)) {
                        log.warn("[multicall] 请求{}失败", entry.getKey(), ex);
                        throw new RuntimeException(ex);
                    }
                    return result;
                });

                completableFutureMap.put(entry.getKey(), future);
            }
            CompletableFuture<Void> allFutures = CompletableFuture
                .allOf(completableFutureMap.values().toArray(new CompletableFuture[0]));
            try {
                allFutures.get(request.getTimeout(), TimeUnit.MILLISECONDS);
            }
            catch (TimeoutException e) {
                log.warn("[multicall] 超时");
            }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            catch (ExecutionException e) {
                log.warn("[multicall] 异常结束", e);
            }
            Map<String, Object> multiCallData = Maps.newHashMap();
            for (Map.Entry<String, CompletableFuture<Object>> entry : completableFutureMap.entrySet()) {
                if (!entry.getValue().isDone()) {
                    log.warn("[multicall] 服务调用在整体超时时间内还未结束(跳过) serviceKey:{}", entry.getKey());
                    continue;
                }

                if (entry.getValue().isCompletedExceptionally()) {
                    log.warn("[multicall] 通过异常结束(跳过). serviceKey:{}", entry.getKey());
                    continue;
                }
                Object data = entry.getValue().getNow(null);
                if (Objects.nonNull(data)) {
                    multiCallData.put(entry.getKey(), data);
                }
            }
            res.setData(multiCallData);
            if (res.getData().size() == request.getRemoteCallFunctorMap().size()) {
                res.setErrcode(Errcode.SUCCESS.code);
            }
        }
        finally {
            if (res.getErrcode() != Errcode.SUCCESS.code) {

            }
        }
        return res;
    }

}