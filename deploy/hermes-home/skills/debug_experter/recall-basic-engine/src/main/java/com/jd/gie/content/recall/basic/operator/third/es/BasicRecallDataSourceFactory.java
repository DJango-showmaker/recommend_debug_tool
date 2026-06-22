package com.jd.gie.content.recall.basic.operator.third.es;

import cn.hutool.core.lang.Opt;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import com.google.common.collect.Maps;
import com.google.common.util.concurrent.Uninterruptibles;
import com.jd.fastjson.JSON;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.model.ESDataSourceConfig;
import com.jd.gie.content.recall.basic.model.UADSDataSourceConfig;
import com.jd.gie.content.recall.basic.model.VearchDataSourceConfig;
import com.jd.gie.content.recall.basic.operator.utils.BeansHolder;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.vearch.VearchClient;
import com.jd.gie.framework.common.config.operators.*;
import com.jd.jim.cli.Cluster;
import com.jd.jim.cli.ReloadableJimClientFactory;
import com.jd.jim.cli.config.ConfigClient;
import com.jd.jim.cli.config.ConfigLongPollingClientFactory;
import com.jd.jsf.gd.config.ConsumerConfig;
import com.jd.jsf.gd.config.RegistryConfig;
import com.jd.jsf.gd.registry.RegistryFactory;
import com.jd.uads.cli.ContextConfig;
import com.jd.uads.cli.UadsClient;
import com.jd.uads.cli.UadsClientFactory;
import org.apache.commons.collections4.map.Flat3Map;
import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpHost;
import org.apache.http.auth.AuthScope;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.apache.http.client.CredentialsProvider;
import org.apache.http.impl.client.BasicCredentialsProvider;
import org.elasticsearch.client.RestClient;
import org.elasticsearch.client.RestClientBuilder;
import org.elasticsearch.client.RestHighLevelClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.IntStream;

public class BasicRecallDataSourceFactory {

    private static final String SERVICE_ENDPOINT = "http://cfs.jim.jd.local";

    private static final Map<BasicRecallDataSourceType, Function<DataSourceConfig, Object>> CLIENT_CREATORS = new Flat3Map<>();

    private static final Map<Integer, Object> DATASOURCE_CACHE = Maps.newConcurrentMap();

    private static volatile RegistryConfig registryConfig;

    static {
        CLIENT_CREATORS.put(BasicRecallDataSourceType.ES, config -> getClient((ESDataSourceConfig) config));
        CLIENT_CREATORS.put(BasicRecallDataSourceType.VEARCH, config -> getClient((VearchDataSourceConfig) config));
        CLIENT_CREATORS.put(BasicRecallDataSourceType.JIMDB, config -> getClient((JimDbConfig) config));
        CLIENT_CREATORS.put(BasicRecallDataSourceType.UADS, config -> getClient((UADSDataSourceConfig) config));
        CLIENT_CREATORS.put(BasicRecallDataSourceType.JSF, config -> getClient((JsfConfig) config));
    }

    public static <T> T getDataSourceClient(BasicRecallDataSourceType type, DataSourceConfig dataSourceConfig) {
        Function<DataSourceConfig, T> clientCreator = (Function<DataSourceConfig, T>) CLIENT_CREATORS.get(type);
        if (clientCreator == null) {
            LogUtil.warn("Unsupported DataSourceType: {}", type);
            return null;
        }

        T client = clientCreator.apply(dataSourceConfig);

        if (client == null) {
            LogUtil.warn("Failed to create client for DataSourceType: {}", type);
            return null;
        }

        try {
            return client;
        }
        catch (ClassCastException e) {
            return null;
        }
    }

    private static Object getClient(JimDbConfig jimDbConfig) {
        String configId;
        Map<String, String> configMap = null;
        try {
            configMap = splitStrMap(jimDbConfig.getConfigId(), ",", ":");
        }
        catch (Exception ignored) {
        }
        String hostDC = BeansHolder.getInstance().getEnvHolder().getCurDC();
        if (configMap != null && !configMap.isEmpty()) {
            configId = configMap.get(hostDC);
            if (configId == null) {
                LogUtil.error("can not fetch configId:{} {}", jimDbConfig.getConfigId(), hostDC);
            }
        }
        else {
            configId = "0";
        }
        LogUtil.info("create jim db data center:{}, configId:{}", hostDC, configId);
        return DATASOURCE_CACHE.computeIfAbsent(Objects.hash(jimDbConfig.getJimUrl(), configId),
                url -> createJimDbClient(jimDbConfig, configId));
    }

    private static Cluster createJimDbClient(JimDbConfig jimDbConfig, String configId) {
        LogUtil.info("creating new JimDbClient for URL: {}", jimDbConfig.getJimUrl());
        ConfigLongPollingClientFactory cfsConfigClientFactory = new ConfigLongPollingClientFactory(SERVICE_ENDPOINT);
        ConfigClient configClient = cfsConfigClientFactory.create();
        ReloadableJimClientFactory jimClientFactory = new ReloadableJimClientFactory();
        jimClientFactory.setConfigClient(configClient);
        jimClientFactory.setJimUrl(jimDbConfig.getJimUrl());
        jimClientFactory.setConfigId(StringUtils.isNotBlank(configId) ? configId : "0");
        jimClientFactory
            .setIoThreadPoolSize(jimDbConfig.getIoThreadPoolSize() > 0 ? jimDbConfig.getIoThreadPoolSize() : 4);
        jimClientFactory
            .setRequestQueueSize(jimDbConfig.getRequestQueueSize() > 0 ? jimDbConfig.getRequestQueueSize() : 10000);
        Cluster cluster = jimClientFactory.getClient();
        LogUtil.info("JimDbClient created successfully for URL: {}", jimDbConfig.getJimUrl());
        return cluster;
    }

    private static Object getClient(ESDataSourceConfig esConfig) {
        if (esConfig == null) {
            throw new IllegalArgumentException("esConfig cannot be null");
        }
        return DATASOURCE_CACHE.computeIfAbsent(Objects.hash(JSON.toJSONString(esConfig)),
                beanId -> createESClient(esConfig));
    }

    private static RestHighLevelClient createESClient(ESDataSourceConfig esConfig) {
        List<HttpHost> hostList = new ArrayList<>();
        String[] hostStrs = esConfig.getGatewayAddress().split(";");
        for (String host : hostStrs) {
            String[] tempArr = host.split(":");
            hostList.add(new HttpHost(tempArr[0], Integer.parseInt(tempArr[1]), "http"));
        }

        RestClientBuilder builder = RestClient.builder(hostList.toArray(new HttpHost[0]));
        final CredentialsProvider credentialsProvider = new BasicCredentialsProvider();
        credentialsProvider.setCredentials(AuthScope.ANY,
                new UsernamePasswordCredentials(esConfig.getUsername(), esConfig.getPassword()));
        // 异步httpclient连接延时配置
        builder.setRequestConfigCallback(requestConfigBuilder -> {
            requestConfigBuilder.setConnectTimeout(esConfig.getConnectTimeOut());
            requestConfigBuilder.setSocketTimeout(esConfig.getSocketTimeOut());
            requestConfigBuilder.setConnectionRequestTimeout(esConfig.getConnectionRequestTimeOut());
            return requestConfigBuilder;
        });
        // 异步httpclient连接数配置
        builder.setHttpClientConfigCallback(httpClientBuilder -> {
            httpClientBuilder.setMaxConnTotal(esConfig.getMaxConnectNum());
            httpClientBuilder.setMaxConnPerRoute(esConfig.getMaxConnectPerRoute());
            httpClientBuilder.setDefaultCredentialsProvider(credentialsProvider);
            httpClientBuilder.setKeepAliveStrategy((response, context) -> TimeUnit.MINUTES.toMillis(3));
            return httpClientBuilder;
        });
        return new RestHighLevelClient(builder);
    }

    private static Object getClient(VearchDataSourceConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("vearch config cannot be null");
        }
        return DATASOURCE_CACHE.computeIfAbsent(Objects.hash(JSON.toJSONString(config)),
                beanId -> createVearchClient(config));
    }

    private static VearchClient createVearchClient(VearchDataSourceConfig config) {
        return new VearchClient(config);
    }

    private static Map<String, String> splitStrMap(String str, String sep1, String sep2) {
        Map<String, String> map = Maps.newHashMap();
        List<String> cols = StrUtil.split(str, sep1, true, true);
        for (String entry : cols) {
            List<String> keyValue = StrUtil.split(entry, sep2, true, true);
            if (keyValue.size() == 2) {
                map.put(keyValue.get(0), keyValue.get(1));
            }
        }
        return map;
    }

    private static Object getClient(UADSDataSourceConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("uads source config cannot be null");
        }
        return DATASOURCE_CACHE.computeIfAbsent(Objects.hash(JSON.toJSONString(config)),
                beanId -> createUADSClient(config));
    }

    private static UadsClient createUADSClient(UADSDataSourceConfig config) {
        ContextConfig contextConfig = new ContextConfig();
        contextConfig.put("service_type", config.getServiceType());
        contextConfig.put("token", config.getToken());
        contextConfig.put("env", config.getEnv());
        if (config.getDuccEnv() != null) {
            contextConfig.put("ducc_env", config.getDuccEnv());
        }
        if (config.getClusterRoom() != null) {
            contextConfig.put("cluster_room", BeansHolder.getInstance().getEnvHolder().getClusterRoom());
        }
        if (config.getUads_sdk_service_jsf_alias() != null) {
            contextConfig.put("uads_sdk_service_jsf_alias", config.getUads_sdk_service_jsf_alias());
        }
        if (config.getQueryBatchSize() > 0) {
            contextConfig.put("query_batch_size", config.getQueryBatchSize());
        }
        if (config.getQueryTimeout() != null) {
            contextConfig.put("rpc_invoke_timeout", config.getQueryTimeout());
        }
        return UadsClientFactory.create(contextConfig);
    }

    private static Object getClient(JsfConfig jsfConfig) {
        if (jsfConfig == null) {
            throw new IllegalArgumentException("JsfConfig cannot be null");
        }
        return DATASOURCE_CACHE.computeIfAbsent(
                Objects.hash(jsfConfig.getInterfaceId(), jsfConfig.getAlias(), jsfConfig.getProtocol(),
                        jsfConfig.getCluster(), jsfConfig.isAsync()),
                beanId -> createJsfClient(jsfConfig, String.valueOf(beanId)));
    }

    private static <T> T createJsfClient(JsfConfig jsfConsumer, String beanId) {
        ConsumerConfig<T> consumerConfig = new ConsumerConfig<>();
        consumerConfig.setId(beanId);
        consumerConfig.setInterfaceId(jsfConsumer.getInterfaceId());
        String jsfServiceJsfAlias = BeansHolder.getInstance()
            .getApplicationConfigHolder()
            .getServiceAlias(jsfConsumer.getAlias());
        if (jsfServiceJsfAlias == null) {
            consumerConfig.setAlias(jsfConsumer.getAlias());
        }
        else {
            consumerConfig.setAlias(jsfServiceJsfAlias);
        }
        consumerConfig.setProtocol(jsfConsumer.getProtocol());
        consumerConfig.setCluster(jsfConsumer.getCluster());
        consumerConfig.setSerialization(jsfConsumer.getSerialization());
        consumerConfig.setTimeout(jsfConsumer.getTimeout());
        consumerConfig.setRegistry(getRegistryConfig());
        consumerConfig.setAsync(jsfConsumer.isAsync());
        consumerConfig.setParameters(MapUtil.emptyIfNull(jsfConsumer.getParameters()));
        return Opt.ofTry(consumerConfig::refer).exceptionOrElse(Opt.ofTry(() -> {
            consumerConfig.setRegistry(createRegistryConfig());
            return consumerConfig.refer();
        }).get());
    }

    private static RegistryConfig getRegistryConfig() {
        if (registryConfig == null) {
            synchronized (BasicRecallDataSourceFactory.class) {
                if (registryConfig == null) {
                    registryConfig = _registryConfig();
                }
            }
        }
        return registryConfig;
    }

    private static RegistryConfig createRegistryConfig() {
        RegistryConfig rc = new RegistryConfig();
        rc.setId("jsfRegistry");
        rc.setIndex("i.jsf.jd.local");
        return rc;
    }

    private static RegistryConfig _registryConfig() {
        return IntStream.range(0, 3).boxed().flatMap(i -> {
            if (i > 0) {
                Uninterruptibles.sleepUninterruptibly(100, TimeUnit.MILLISECONDS);
            }
            return RegistryFactory.getRegistryConfigs()
                .stream()
                .filter(registryConfig -> "jsfRegistry".equals(registryConfig.getProtocol()));
        }).findFirst().orElseGet(RegistryFactory::defaultConfig);
    }

}