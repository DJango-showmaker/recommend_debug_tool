package com.jd.gie.content.recall.basic.operator.utils.registry;

import com.jd.gie.content.recall.basic.operator.utils.http.HttpClient;
import com.jd.registry.client.model.ServiceItem;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.List;

@Getter
@Component
@Slf4j
public class Ha3QrsSQLProviders extends AbstractRegistryProviders {

    @Value("${tianji.registry.interface.alias:test_qrs_cluster}")
    protected String alias;

    @Value("${tianji.registry.interface.id:TianjiTest.Qrs.SearchSql}")
    protected String interfaceId;

    @Value("${tianji.registry.port:45800}")
    private int port;

    @PostConstruct
    private void initProviders() {
        initRegistry();
    }

    private final HttpClientPool clientPool = new HttpClientPool();

    public HttpClient getProxy() {
        List<String> providers = getAllProvider();
        if (providers == null || providers.isEmpty()) {
            return null;
        }
        String host = providers.get(random.nextInt(providers.size()));
        return clientPool.getServiceProxy(host, port);
    }

    @Override
    protected void onAdd(List<ServiceItem> items) {
        for (ServiceItem item : items) {
            clientPool.getOrCreate(item.getIp(), port);
        }
    }

    @Override
    protected void onRemove(List<ServiceItem> items) {
        for (ServiceItem item : items) {
            clientPool.remove(item.getIp(), port);
        }
    }

    @Override
    protected void onUpdate(List<ServiceItem> items) {
        for (ServiceItem item : items) {
            clientPool.remove(item.getIp(), port);
            clientPool.getOrCreate(item.getIp(), port);
        }
    }

}
