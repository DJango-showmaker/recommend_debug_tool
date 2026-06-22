package com.jd.gie.content.recall.basic.operator.utils.registry;

import com.jd.registry.api.ProtocolEnum;
import com.jd.registry.client.*;
import com.jd.registry.client.listener.ServiceEventListener;
import com.jd.registry.client.model.ServiceItem;
import com.jd.registry.client.model.ServiceSubscriber;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

@Slf4j
public abstract class AbstractRegistryProviders {

    protected abstract String getAlias();

    protected abstract String getInterfaceId();

    protected static final Random random = new Random(System.currentTimeMillis());

    protected ServiceSubscriber serviceSubscriber;

    protected void initRegistry() {
        RegistryClient registryClient = getRegistryClient();
        serviceSubscriber = registryClient.subscribeService(getInterfaceId(), getAlias(), ProtocolEnum.jsf, true,
                new ServiceEventListener() {
                    @Override
                    public void update(String name, List<ServiceItem> updateItems) {
                        log.info("用户监听器回调：update:{},{}", name, updateItems);
                        onUpdate(updateItems);
                    }

                    @Override
                    public void add(String name, List<ServiceItem> addItems) {
                        log.info("用户监听器回调：add:{},{}", name, addItems);
                        onAdd(addItems);
                    }

                    @Override
                    public void remove(String name, List<ServiceItem> removeItems) {
                        log.info("用户监听器回调：remove:{},{}", name, removeItems);
                        onRemove(removeItems);
                    }
                });

        List<ServiceItem> serviceItems = serviceSubscriber.peekData();
        log.info("查查订阅结果:{}", serviceItems);
        serviceSubscriber.peekUnhealthyData();
    }

    protected static @NotNull RegistryClient getRegistryClient() {
        DefaultRegistryClientConfig registryClientConfig = DefaultRegistryClientConfigBuilder.create()
            .index("i.jsf.jd.local")
            .build();

        ProviderHealthCheckConfig providerHealthCheckConfig = new ProviderHealthCheckConfig() {
            @Override
            // 是否开启健康检查
            public boolean enableCheck() {
                return true;
            }

            @Override
            public int getHealthCheckInterval() {
                return 3000;
            }

            @Override
            public int getHealthCheckTimeout() {
                return 30;
            }
        };

        return RegistryClientFactory.getRegistryClientWithHealthCheckSubscribe(registryClientConfig,
                providerHealthCheckConfig, 10);
    }

    public String getProvider() {
        List<ServiceItem> serviceItems = serviceSubscriber.peekData();
        if (serviceItems == null || serviceItems.isEmpty()) {
            return null;
        }
        int randomIndex = random.nextInt(serviceItems.size());
        ServiceItem selectedItem = serviceItems.get(randomIndex);
        return selectedItem.getIp();
    }

    public List<String> getAllProvider() {
        List<ServiceItem> serviceItems = serviceSubscriber.peekData();
        if (serviceItems == null || serviceItems.isEmpty()) {
            return null;
        }
        return serviceItems.stream().map(ServiceItem::getIp).collect(Collectors.toList());
    }

    protected void onUpdate(List<ServiceItem> items) {
    }

    protected void onAdd(List<ServiceItem> items) {
    }

    protected void onRemove(List<ServiceItem> items) {
    }

}
