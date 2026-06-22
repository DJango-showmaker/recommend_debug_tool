package com.jd.gie.content.recall.basic.operator.utils.registry;

import com.jd.gie.content.recall.basic.model.HttpConfig;
import com.jd.gie.content.recall.basic.operator.utils.http.HttpClient;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
public class HttpClientPool {

    private final Map<String, HttpClient> clients = new ConcurrentHashMap<>();

    private final HttpConfig defaultHttpConfig;

    public HttpClientPool() {
        this.defaultHttpConfig = new HttpConfig();
        this.defaultHttpConfig.setConnTimeoutMs(200);
        this.defaultHttpConfig.setReadTimeoutMs(1000);
        this.defaultHttpConfig.setCallTimeoutMs(1000);
        this.defaultHttpConfig.getHeaders().put("Content-Type", "application/json");
    }

    public HttpClientPool(HttpConfig defaultConfig) {
        this.defaultHttpConfig = defaultConfig != null ? defaultConfig : new HttpConfig();
    }

    /**
     * 获取或创建客户端连接
     * @param host 主机地址
     * @param port 端口
     * @return StarlightClient 客户端实例
     */
    public HttpClient getOrCreate(String host, int port) {
        return getOrCreate(host, port, null);
    }

    /**
     * 获取或创建客户端连接（支持自定义配置）
     * @param host 主机地址
     * @param port 端口
     * @param config 自定义 HTTP 配置
     * @return StarlightClient 客户端实例
     */
    public HttpClient getOrCreate(String host, int port, HttpConfig config) {
        String key = host + ":" + port;
        return clients.computeIfAbsent(key, k -> {
            log.info("Creating new HttpClient for {}:{}", host, port);
            return new HttpClient(host, port, config == null ? this.defaultHttpConfig : config);
        });
    }

    /**
     * 移除并销毁客户端连接
     * @param host 主机地址
     * @param port 端口
     */
    public void remove(String host, int port) {
        String key = host + ":" + port;
        HttpClient client = clients.remove(key);
        if (client != null) {
            log.info("Destroying client for {}:{}", host, port);
        }
    }

    /**
     * 获取服务代理（使用默认配置）
     * @param host 主机地址
     * @param port 端口
     * @return QPGrpcService 服务代理
     */
    public HttpClient getServiceProxy(String host, int port) {
        String key = host + ":" + port;
        return clients.get(key);
    }

    /**
     * 获取当前池中的客户端数量
     * @return 客户端数量
     */
    public int size() {
        return clients.size();
    }

    /**
     * 关闭所有客户端连接
     */
    public void shutdown() {
        log.info("Shutting down HttpClientPool, closing {} clients", clients.size());
        clients.forEach((key, client) -> {
            try {
                log.info("Destroying HttpClient for key: {}", key);
            }
            catch (Exception e) {
                log.error("Error destroying client for key: {}", key, e);
            }
        });
        clients.clear();
    }

}
