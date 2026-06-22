package com.jd.gie.content.recall.basic.operator.utils.config;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;
import com.jd.gie.content.recall.basic.operator.utils.DongRegistryManager;
import com.jd.laf.config.spring.annotation.LafValue;
import com.jd.registry.api.ProtocolEnum;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * DongRegistry 客户端初始化器
 *
 * 通过 @LafValue 监听 "service.alias.list" 配置变更，动态订阅服务
 *
 * 配置格式（service.alias.list）： Map<registryService, List<ServiceDiscoveryConfig>> - key:
 * 服务名称（registryService） - value: 该服务下的不同 alias 列表
 *
 * 注意：多个 service 下的 alias 不会重复
 *
 * @author pzl
 */
@Component
@Slf4j
public class DongRegistryInitializer {

    final String INDEX = "i.jsf.jd.com";

    final ProtocolEnum PROTOCOL = ProtocolEnum.http;

    /**
     * 监听配置变更，动态初始化服务订阅 配置格式（JSON 字符串）：Map<registryService, List<ServiceDiscoveryConfig>>
     * - key: 服务名称（registryService） - value: 该服务下的不同 alias 列表
     *
     * 注意：多个 service 下的 alias 不会重复
     * @param serviceAliasMapJson 服务别名配置映射的 JSON 字符串
     */
    @LafValue(name = "components", key = "service.alias.list")
    public void createDongRegistryClient(String serviceAliasMapJson) {
        try {
            if (serviceAliasMapJson == null || serviceAliasMapJson.trim().isEmpty()) {
                log.warn("serviceAliasMapJson 为空，跳过 DongRegistry 配置监听初始化");
                return;
            }

            // 解析 JSON 字符串为 Map<String, List<ServiceDiscoveryConfig>>
            Map<String, List<ServiceDiscoveryConfig>> serviceAliasMap = JSON.parseObject(serviceAliasMapJson,
                    new TypeReference<Map<String, List<ServiceDiscoveryConfig>>>() {
                    });

            if (serviceAliasMap == null || serviceAliasMap.isEmpty()) {
                log.warn("解析后的 serviceAliasMap 为空，跳过 DongRegistry 配置监听初始化");
                return;
            }

            log.info("收到 DongRegistry 配置变更，开始初始化服务订阅，共 {} 个服务", serviceAliasMap.size());

            int totalSubscribed = 0;
            int totalSkipped = 0;
            int totalFailed = 0;

            // 遍历每个服务
            for (Map.Entry<String, List<ServiceDiscoveryConfig>> entry : serviceAliasMap.entrySet()) {
                String service = entry.getKey();
                List<ServiceDiscoveryConfig> aliasConfigList = entry.getValue();

                if (service == null || service.trim().isEmpty()) {
                    log.warn("跳过无效的服务名称: service=null");
                    continue;
                }

                if (aliasConfigList == null || aliasConfigList.isEmpty()) {
                    log.warn("服务 {} 的 alias 列表为空，跳过", service);
                    continue;
                }

                // 遍历该服务下的每个 alias 配置
                for (ServiceDiscoveryConfig aliasConfig : aliasConfigList) {
                    if (aliasConfig == null) {
                        log.warn("跳过空的 ServiceDiscoveryConfig: service={}", service);
                        continue;
                    }

                    String alias = aliasConfig.getAlias();
                    if (alias == null || alias.trim().isEmpty()) {
                        log.warn("跳过 alias 为空的配置: service={}", service);
                        continue;
                    }

                    // 获取注册中心地址（注意：字段名是 idex，可能是 typo）

                    // 获取是否自动上线（默认 true）
                    Boolean autoOnline = aliasConfig.getAutoOnline();
                    if (autoOnline == null) {
                        autoOnline = true;
                    }

                    try {
                        // 检查是否已订阅（DongRegistryManager 内部也会检查，这里提前检查用于日志）
                        if (DongRegistryManager.isSubscribed(alias)) {
                            log.debug("服务已订阅，跳过: service={}, alias={}", service, alias);
                            totalSkipped++;
                            continue;
                        }

                        // 订阅服务
                        log.info("订阅服务: service={}, alias={}, index={}, protocol={}, autoOnline={}", service, alias,
                                INDEX, PROTOCOL, autoOnline);

                        DongRegistryManager.subscribe(service, alias, INDEX, PROTOCOL, autoOnline, true); // 启用健康检查

                        int healthyCount = DongRegistryManager.getHealthyServiceCount(alias);
                        log.info("订阅完成: service={}, alias={}, 健康实例数={}", service, alias, healthyCount);

                        if (healthyCount == 0) {
                            log.warn("警告：服务实例数为0，请检查 Python 服务是否已注册: service={}, alias={}", service, alias);
                        }

                        totalSubscribed++;

                    }
                    catch (Exception e) {
                        log.error("订阅服务失败: service={}, alias={}, index={}", service, alias, INDEX, e);
                        totalFailed++;
                    }
                }
            }

            log.info("DongRegistry 配置监听初始化完成: 成功订阅={}, 跳过={}, 失败={}", totalSubscribed, totalSkipped, totalFailed);

        }
        catch (Exception e) {
            log.error("解析或处理 DongRegistry 配置失败: {}", serviceAliasMapJson, e);
        }
    }

}
