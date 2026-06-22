package com.jd.gie.content.recall.basic.operator.utils;

import com.google.common.collect.Lists;
import com.jd.registry.api.ProtocolEnum;
import com.jd.registry.client.*;
import com.jd.registry.client.listener.ServiceEventListener;
import com.jd.registry.client.model.ServiceItem;
import com.jd.registry.client.model.ServiceSubscriber;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * DongRegistry 全局管理器 统一管理所有服务订阅、健康检查和轮询选择
 *
 * 使用方式: <pre>
 * // 1. 应用启动时订阅服务
 * DongRegistryManager.subscribe("python-ai-service", "test", "test.i.jsf.jd.local");
 *
 * // 2. 请求时轮询选择实例
 * ServiceItem serviceItem = DongRegistryManager.selectServiceItem("test");
 * String url = DongRegistryManager.buildUrl(serviceItem, "/api/predict");
 *
 * // 3. 使用统一的 HttpUtil 发送请求
 * HttpUtil.httpPostCallInternal(client, url, jsonBody, headers);
 * </pre>
 *
 * @author pzl
 */
@Slf4j
public class DongRegistryManager {

    // 全局唯一的注册中心客户端
    private static volatile RegistryClient globalRegistryClient;

    // 记录当前使用的 index（防御性校验）
    private static volatile String currentIndex = null;

    // 存储每个 alias 的健康服务列表（key: alias, value: ServiceItem 列表，基于 ip:port 去重）
    private static final ConcurrentHashMap<String, CopyOnWriteArrayList<ServiceItem>> healthyServicesMap = new ConcurrentHashMap<>();

    // 存储每个 alias 的轮询计数器
    private static final ConcurrentHashMap<String, AtomicInteger> roundRobinCounters = new ConcurrentHashMap<>();

    // 存储每个 alias 的订阅者
    private static final ConcurrentHashMap<String, ServiceSubscriber> subscriberMap = new ConcurrentHashMap<>();

    // 默认配置
    private static final int DEFAULT_HEALTH_CHECK_INTERVAL = 3000; // ms

    private static final int DEFAULT_HEALTH_CHECK_TIMEOUT = 30; // ms

    private static final int DEFAULT_SUBSCRIBE_TIMEOUT = 10; // s

    /**
     * 订阅服务
     * @param service 服务名称
     * @param alias 服务别名（唯一标识）
     * @param index 注册中心地址
     */
    public static synchronized void subscribe(String service, String alias, String index) {
        subscribe(service, alias, index, ProtocolEnum.http, true, true);
    }

    /**
     * 订阅服务（完整参数）
     * @param service 服务名称
     * @param alias 服务别名（唯一标识）
     * @param index 注册中心地址
     * @param protocol 协议类型
     * @param autoOnline 是否自动上线
     * @param enableHealthCheck 是否启用健康检查
     */
    public static synchronized void subscribe(String service, String alias, String index, ProtocolEnum protocol,
            Boolean autoOnline, Boolean enableHealthCheck) {
        if (service == null || service.trim().isEmpty()) {
            throw new IllegalArgumentException("service must not be blank");
        }
        if (alias == null || alias.trim().isEmpty()) {
            throw new IllegalArgumentException("alias must not be blank");
        }
        if (index == null || index.trim().isEmpty()) {
            throw new IllegalArgumentException("index must not be blank");
        }

        // 检查是否已订阅
        if (subscriberMap.containsKey(alias)) {
            log.warn("服务别名 {} 已订阅，跳过重复订阅", alias);
            return;
        }

        // 校验 index 一致性（防御性编程）
        if (currentIndex != null && !currentIndex.equals(index)) {
            log.warn("检测到不同的 registry index，当前使用: {}, 尝试使用: {}，将使用当前 index", currentIndex, index);
        }

        log.info("开始订阅服务: service={}, alias={}, index={}", service, alias, index);

        // 初始化全局 RegistryClient
        if (globalRegistryClient == null) {
            currentIndex = index;
            initializeGlobalRegistryClient(index, enableHealthCheck);
        }

        // 初始化健康服务列表
        healthyServicesMap.putIfAbsent(alias, new CopyOnWriteArrayList<>());

        // 创建服务订阅
        ServiceSubscriber serviceSubscriber = globalRegistryClient.subscribeService(service, alias, protocol,
                autoOnline, new ServiceEventListener() {
                    @Override
                    public void update(String name, List<ServiceItem> updateItems) {
                        // update 是全量数据，创建新列表后原子替换，避免并发读取时看到空列表
                        // 基于 ip:port 去重
                        log.info("DongRegistry 服务更新(全量): alias={}, size:{}  items={}, name={}", alias,
                                Optional.ofNullable(updateItems).orElse(Lists.newArrayList()).size(), updateItems,
                                name);
                        // CopyOnWriteArrayList<ServiceItem> healthyList =
                        // healthyServicesMap.get(alias);
                        // 创建新列表，避免并发问题
                        CopyOnWriteArrayList<ServiceItem> newList = new CopyOnWriteArrayList<>();
                        if (updateItems != null && !updateItems.isEmpty()) {
                            // 使用 Set 记录已添加的 key，实现基于 ip:port 的去重
                            Set<String> addedKeys = new HashSet<>();
                            for (ServiceItem item : updateItems) {
                                String key = buildServiceItemKey(item);
                                if (key != null && !addedKeys.contains(key)) {
                                    newList.add(item);
                                    addedKeys.add(key);
                                }
                            }
                            // 原子替换整个列表
                            healthyServicesMap.put(alias, newList);
                            log.info("服务列表已更新: alias={}, 健康实例数={}", alias, newList.size());
                        }
                    }

                    @Override
                    public void add(String name, List<ServiceItem> addItems) {
                        // add 是增量数据，添加到现有列表，基于 ip:port 去重
                        log.info("DongRegistry 服务新增(增量): alias={}, items={}, name={}", alias, addItems, name);
                        CopyOnWriteArrayList<ServiceItem> healthyList = healthyServicesMap.get(alias);
                        if (healthyList != null && addItems != null && !addItems.isEmpty()) {
                            int beforeSize = healthyList.size();
                            for (ServiceItem item : addItems) {
                                String key = buildServiceItemKey(item);
                                if (key != null && findServiceItemByKey(healthyList, key) == null) {
                                    healthyList.add(item);
                                }
                            }
                            int afterSize = healthyList.size();
                            log.info("服务实例已添加: alias={}, 尝试添加数={}, 实际新增数={}, 当前总数={}", alias, addItems.size(),
                                    afterSize - beforeSize, afterSize);
                        }
                    }

                    @Override
                    public void remove(String name, List<ServiceItem> removeItems) {
                        // remove 是减少的数据，从现有列表中移除，基于 ip:port 匹配
                        log.info("DongRegistry 服务移除(增量): alias={}, items={}, name={}", alias, removeItems, name);
                        CopyOnWriteArrayList<ServiceItem> healthyList = healthyServicesMap.get(alias);
                        if (healthyList != null && removeItems != null && !removeItems.isEmpty()) {
                            int beforeSize = healthyList.size();
                            for (ServiceItem item : removeItems) {
                                String key = buildServiceItemKey(item);
                                if (key != null) {
                                    removeServiceItemByKey(healthyList, key);
                                }
                            }
                            int afterSize = healthyList.size();
                            log.info("服务实例已移除: alias={}, 尝试移除数={}, 实际移除数={}, 当前总数={}", alias, removeItems.size(),
                                    beforeSize - afterSize, afterSize);
                        }
                    }
                });

        // 存储订阅者
        subscriberMap.put(alias, serviceSubscriber);

        // 初始化轮询计数器
        roundRobinCounters.putIfAbsent(alias, new AtomicInteger(0));

        // 获取初始服务列表
        List<ServiceItem> initialServices = serviceSubscriber.peekData();
        CopyOnWriteArrayList<ServiceItem> healthyList = healthyServicesMap.get(alias);
        if (healthyList != null && initialServices != null && !initialServices.isEmpty()) {
            // 基于 ip:port 去重添加
            for (ServiceItem item : initialServices) {
                String key = buildServiceItemKey(item);
                if (key != null && findServiceItemByKey(healthyList, key) == null) {
                    healthyList.add(item);
                }
            }
        }

        int healthyCount = getHealthyServiceCount(alias);
        log.info("服务订阅完成: alias={}, 健康实例数={}", alias, healthyCount);

        if (healthyCount == 0) {
            log.warn("警告：服务实例数为0，请检查 Python 服务是否已注册: service={}, alias={}", service, alias);
        }
    }

    /**
     * 构建 ServiceItem 的唯一标识 key（ip:port）
     * @param item 服务实例
     * @return ip:port 格式的 key
     */
    private static String buildServiceItemKey(ServiceItem item) {
        if (item == null) {
            return null;
        }
        return item.getIp() + ":" + item.getPort();
    }

    /**
     * 根据 key 查找 ServiceItem
     * @param list 服务实例列表
     * @param key ip:port 格式的 key
     * @return 找到的 ServiceItem，如果不存在返回 null
     */
    private static ServiceItem findServiceItemByKey(List<ServiceItem> list, String key) {
        if (list == null || key == null) {
            return null;
        }
        for (ServiceItem item : list) {
            if (key.equals(buildServiceItemKey(item))) {
                return item;
            }
        }
        return null;
    }

    /**
     * 根据 key 从 List 中移除 ServiceItem
     * @param list 服务实例列表
     * @param key ip:port 格式的 key
     * @return true 如果成功移除
     */
    private static boolean removeServiceItemByKey(List<ServiceItem> list, String key) {
        if (list == null || key == null) {
            return false;
        }
        return list.removeIf(item -> key.equals(buildServiceItemKey(item)));
    }

    /**
     * 初始化全局注册中心客户端
     */
    private static void initializeGlobalRegistryClient(String index, Boolean enableHealthCheck) {
        DefaultRegistryClientConfig clientConfig = DefaultRegistryClientConfigBuilder.create().index(index).build();

        if (Boolean.TRUE.equals(enableHealthCheck)) {
            ProviderHealthCheckConfig healthCheckConfig = new ProviderHealthCheckConfig() {
                @Override
                public boolean enableCheck() {
                    return true;
                }

                @Override
                public int getHealthCheckInterval() {
                    return DEFAULT_HEALTH_CHECK_INTERVAL;
                }

                @Override
                public int getHealthCheckTimeout() {
                    return DEFAULT_HEALTH_CHECK_TIMEOUT;
                }
            };

            globalRegistryClient = RegistryClientFactory.getRegistryClientWithHealthCheckSubscribe(clientConfig,
                    healthCheckConfig, DEFAULT_SUBSCRIBE_TIMEOUT);
        }
        else {
            globalRegistryClient = RegistryClientFactory.getDefaultRegistryClient(clientConfig);
        }

        log.info("全局 RegistryClient 初始化完成: index={}", index);
    }

    /**
     * 使用轮询策略选择一个服务实例
     * @param alias 服务别名
     * @return 选中的服务实例
     * @throws IllegalStateException 如果没有可用实例
     */
    public static ServiceItem selectServiceItem(String alias) {
        CopyOnWriteArrayList<ServiceItem> healthyList = healthyServicesMap.get(alias);

        if (healthyList == null || healthyList.isEmpty()) {
            throw new IllegalStateException("没有可用的服务实例: alias=" + alias + "，请检查服务是否已订阅或 Python 服务是否已注册");
        }

        AtomicInteger counter = roundRobinCounters.get(alias);
        if (counter == null) {
            counter = new AtomicInteger(0);
            roundRobinCounters.putIfAbsent(alias, counter);
        }

        int index = Math.abs(counter.getAndIncrement() % healthyList.size());
        ServiceItem selected = healthyList.get(index);

        log.debug("轮询选择服务实例: alias={}, index={}/{}, ip={}:{}", alias, index, healthyList.size(), selected.getIp(),
                selected.getPort());

        return selected;
    }

    /**
     * 构建完整的 HTTP URL
     * @param serviceItem 服务实例
     * @param path 请求路径
     * @return 完整 URL
     */
    public static String buildUrl(ServiceItem serviceItem, String path) {
        if (serviceItem == null) {
            throw new IllegalArgumentException("serviceItem must not be null");
        }
        if (path == null || path.trim().isEmpty()) {
            throw new IllegalArgumentException("path must not be blank");
        }

        String host = serviceItem.getIp();
        int port = serviceItem.getPort();

        // 确保 path 以 / 开头
        if (!path.startsWith("/")) {
            path = "/" + path;
        }

        return String.format("http://%s:%d%s", host, port, path);
    }

    /**
     * 获取指定 alias 的健康实例数量
     * @param alias 服务别名
     * @return 健康实例数量
     */
    public static int getHealthyServiceCount(String alias) {
        CopyOnWriteArrayList<ServiceItem> healthyList = healthyServicesMap.get(alias);
        return healthyList != null ? healthyList.size() : 0;
    }

    /**
     * 获取指定 alias 的所有健康实例
     * @param alias 服务别名
     * @return 健康实例列表（不可变副本）
     */
    public static List<ServiceItem> getHealthyServices(String alias) {
        CopyOnWriteArrayList<ServiceItem> healthyList = healthyServicesMap.get(alias);
        return healthyList != null ? new ArrayList<>(healthyList) : List.of();
    }

    /**
     * 检查指定 alias 是否已订阅
     * @param alias 服务别名
     * @return true 如果已订阅
     */
    public static boolean isSubscribed(String alias) {
        return subscriberMap.containsKey(alias);
    }

    /**
     * 获取已订阅的服务数量（用于监控）
     * @return 已订阅服务数
     */
    public static int getSubscribedServiceCount() {
        return subscriberMap.size();
    }

    /**
     * 清除所有订阅（仅用于测试）
     */
    public static synchronized void clearAll() {
        subscriberMap.clear();
        healthyServicesMap.clear();
        roundRobinCounters.clear();
        globalRegistryClient = null;
        log.warn("已清除所有 DongRegistry 订阅");
    }

}
