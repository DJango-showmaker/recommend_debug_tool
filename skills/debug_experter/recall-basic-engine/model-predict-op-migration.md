# ModelPredictOp 迁移梳理

本文档梳理以下 graph 节点在当前代码库内执行的关键动作、相关 Java 代码和内部依赖，方便迁移到另一个服务时对齐行为。

```groovy
model-sku = com.jd.ninen.intelligence.recall.ops.ModelPredictOp(pre)
    .property(description='', type='common')
    .with(dimension='sku', modelKey='kuaiformer-home-floor-fd');
```

关注的 8 个动作：

1. 从请求里拿 `pin`
2. 读取 `requestId`，作为 `sessionId`
3. 根据 `modelKey + deploymentEnv + doubleFlow` 拼查找 key
4. 从 `jimClient3` 中拿真实 `modelName`
5. 按 `ModelProxyService` 的格式构造 `FeatureServiceRequest`
6. 从 `ranker_proxy_conf` 对应配置拿 `modelName` 的 JSF proxy
7. 调用 `ProxyService.Proxy`
8. 取 `output(0).tensor.floatValList`

---

## 0. 总体调用链

核心链路如下：

```text
ModelPredictOp.init(NodeAttr)
  -> 读取 modelKey / clusterId / policy / doubleFlow / deploymentEnv

ModelPredictOp.execute(GraphContext)
  -> RecallRequestUtil.getRequestMap(requestObj)
  -> 读取 pin
  -> 根据 modelKey 和 deploymentEnv 拼 JimDB 查询 key
  -> SpringContextUtils.getBean(clusterId) 获取 jimClient3
  -> cluster.get(key) 获取真实 modelName
  -> SpringContextUtils.getBean("rankerProxyConf", LoadConsumerUtils.class)
  -> PolicyManager.getInstance().getModelProxyService(policy)
  -> ModelProxyService.build9nProxyParam(...)
  -> ModelProxyService.invoke9nProxy(...)
  -> proxyResponse.getModelResponse().getOutput(0).getTensor().getFloatValList()
  -> RecallRequestUtil.addParamToRequestMap(graphContext, "queries", queries)
```

主要内部文件：

| 作用 | 文件 |
|---|---|
| graph 节点本体 | `intelligence-recall-server/src/main/java/com/jd/ninen/intelligence/recall/ops/ModelPredictOp.java` |
| 模型请求构造和调用 | `intelligence-recall-server/src/main/java/com/jd/ninen/intelligence/recall/impl/predict/ModelProxyService.java` |
| 模型 proxy 策略分发 | `intelligence-recall-server/src/main/java/com/jd/ninen/intelligence/recall/impl/predict/PolicyManager.java` |
| 请求上下文读写 | `intelligence-recall-common/src/main/java/com/jd/ninen/util/RecallRequestUtil.java` |
| 常量定义 | `intelligence-recall-common/src/main/java/com/jd/ninen/util/RecallConstant.java` |
| 9n proxy consumer 容器 | `intelligence-recall-server/src/main/java/com/jd/ninen/intelligence/recall/util/LoadConsumerUtils.java` |
| `rankerProxyConf` bean 定义 | `intelligence-recall-server/src/main/java/com/jd/ninen/ducc/LoadConsumerUtisConfigureation.java` |
| DUCC 配置监听 | `intelligence-recall-server/src/main/java/com/jd/ninen/ducc/DuccListener.java` |
| JSF consumer 封装 | `intelligence-recall-server/src/main/java/com/jd/ninen/intelligence/recall/impl/predict/JsfConsumerBean.java` |
| `jimClient3` Spring bean | `dataConfig.xml` |

---

## A. 新框架可直接复刻的全链路抽象代码

如果新框架读不到当前代码本体，可以按下面的 Java 代码重建这条链路。代码刻意去掉了旧 graph 框架依赖，例如 `BaseOperator`、`GraphContext`、`SpringContextUtils`、`RecallRequestUtil`、`PolicyManager`，只保留行为契约。

### A.1 核心服务：从请求生成 `queries`

这段代码覆盖 8 个核心动作：

```java
package your.package.recall;

import com.google.protobuf.ByteString;
import com.jd.NineNService.Proxy;
import com.jd.jsf.gd.util.RpcContext;
import org.apache.commons.lang3.StringUtils;
import org.jd.di.ai9n.infer.ErrorCode;
import org.jd.di.ai9n.infer.Feature;
import org.jd.di.ai9n.infer.FeatureList;
import org.jd.di.ai9n.infer.FeatureLists;
import org.jd.di.ai9n.infer.FeatureServiceRequest;
import org.jd.di.ai9n.infer.IDType;
import org.jd.di.ai9n.infer.Identity;
import org.jd.di.ai9n.infer.PredictorResponse;
import org.jd.di.ai9n.infer.RawFeature;
import org.jd.di.ai9n.infer.RequestHeader;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class ModelPredictEmbeddingService {

    public static final String DEFAULT_CLUSTER_ID = "jimClient3";
    public static final String DEFAULT_POLICY = "modelProxyService";
    public static final String DEFAULT_MODEL_KEY = "kuaiformer-home-floor-fd";

    public static final String PARAM_PIN = "pin";
    public static final String PARAM_REQUEST_ID = "requestId";
    public static final String PARAM_MODEL_NAME = "modelName";
    public static final String PARAM_QUERIES = "queries";

    private static final String COMMON_KEY_PIN = "user_log_acct";
    private static final String ITEM_KEY_CMTID = "cmt_id";
    private static final String RPC_PBINFO_KEY = ".pbinfo.jd.di.ai9n.infer.ProxyService";
    private static final String RPC_PBINFO_VALUE = "org.jd.di.ai9n.infer.";

    private final ModelNameResolver modelNameResolver;
    private final ProxyRegistry proxyRegistry;
    private final ModelPredictConfig config;

    public ModelPredictEmbeddingService(ModelNameResolver modelNameResolver,
                                        ProxyRegistry proxyRegistry,
                                        ModelPredictConfig config) {
        this.modelNameResolver = modelNameResolver;
        this.proxyRegistry = proxyRegistry;
        this.config = config;
    }

    public ModelPredictResult predict(Map<String, Object> requestParams) {
        String pin = toStringValue(requestParams.get(PARAM_PIN));
        if (StringUtils.isBlank(pin)) {
            return ModelPredictResult.empty("pin is blank");
        }

        String modelLookupKey = buildModelLookupKey(config.getModelKey(), config.getDeploymentEnv(), config.isDoubleFlow());
        String modelName = modelNameResolver.resolve(config.getClusterId(), modelLookupKey);
        if (StringUtils.isBlank(modelName)) {
            return ModelPredictResult.empty("modelName is blank for key: " + modelLookupKey);
        }

        requestParams.put(PARAM_MODEL_NAME, modelName);

        FeatureServiceRequest modelRequest = buildFeatureServiceRequest(requestParams, modelName);
        PredictorResponse modelResponse = invokeProxy(modelName, modelRequest);

        List<Float> queries = extractQueries(modelResponse);
        requestParams.put(PARAM_QUERIES, queries);

        return new ModelPredictResult(modelName, queries, null);
    }

    private static String buildModelLookupKey(String modelKey, String deploymentEnv, boolean doubleFlow) {
        if (doubleFlow) {
            return modelKey + "_" + deploymentEnv;
        }
        return modelKey;
    }

    private static FeatureServiceRequest buildFeatureServiceRequest(Map<String, Object> params, String modelName) {
        String pin = toStringValue(params.get(PARAM_PIN));
        String requestId = toStringValue(params.get(PARAM_REQUEST_ID));

        Map<String, FeatureList> commonFeatureMap = new HashMap<>();
        Map<String, Long> dateInfo = currentDateInfo();
        putInt64Feature(commonFeatureMap, "week", dateInfo.getOrDefault("week", 1L));
        putInt64Feature(commonFeatureMap, "month", dateInfo.getOrDefault("month", 1L));
        putInt64Feature(commonFeatureMap, "day", dateInfo.getOrDefault("day", 1L));
        putInt64Feature(commonFeatureMap, "hour", dateInfo.getOrDefault("hour", 1L));
        putInt64Feature(commonFeatureMap, "minute", dateInfo.getOrDefault("minute", 1L));
        putInt64Feature(commonFeatureMap, "pit_index", 0L);
        putInt64Feature(commonFeatureMap, "page_id", 0L);
        putStringFeature(commonFeatureMap, COMMON_KEY_PIN, pin);

        Map<String, FeatureList> itemFeatureMap = new HashMap<>();
        putInt64Feature(itemFeatureMap, ITEM_KEY_CMTID, 0L);

        RawFeature rawFeature = RawFeature.newBuilder()
                .setItems(FeatureLists.newBuilder().putAllFeatureList(itemFeatureMap).build())
                .setCommon(FeatureLists.newBuilder().putAllFeatureList(commonFeatureMap).build())
                .build();

        List<IDType> itemIds = new ArrayList<>();
        itemIds.add(IDType.newBuilder().setInt64Id(0L).build());

        Identity identity = Identity.newBuilder()
                .setUserPin(pin.toLowerCase())
                .addAllItemIds(itemIds)
                .build();

        RequestHeader requestHeader = RequestHeader.newBuilder()
                .setModelName(modelName)
                .setSessionId(requestId)
                .build();

        return FeatureServiceRequest.newBuilder()
                .setHeader(requestHeader)
                .setIdentity(identity)
                .setRawFeature(ByteString.copyFrom(rawFeature.toByteArray()))
                .build();
    }

    private PredictorResponse invokeProxy(String modelName, FeatureServiceRequest modelRequest) {
        Proxy proxy = proxyRegistry.getProxy(modelName);
        if (proxy == null) {
            throw new IllegalStateException("proxy not found for modelName: " + modelName);
        }

        RpcContext.getContext().setAttachment(RPC_PBINFO_KEY, RPC_PBINFO_VALUE);
        PredictorResponse response = proxy.Proxy(modelRequest);

        ErrorCode errorCode = response.getHeader().getErrorCode();
        if (!Objects.equals(errorCode, ErrorCode.OK)
                && !Objects.equals(errorCode, ErrorCode.ERROR_PARTIAL_FAILED)) {
            throw new IllegalStateException("invoke proxy failed, errorCode: " + errorCode);
        }
        return response;
    }

    private static List<Float> extractQueries(PredictorResponse response) {
        if (response == null || response.getOutputCount() == 0 || response.getOutput(0) == null) {
            return new ArrayList<>();
        }
        return response.getOutput(0).getTensor().getFloatValList();
    }

    private static void putInt64Feature(Map<String, FeatureList> target, String key, long value) {
        Feature feature = Feature.newBuilder().setInt64Value(value).build();
        target.put(key, FeatureList.newBuilder().addFeature(feature).build());
    }

    private static void putStringFeature(Map<String, FeatureList> target, String key, String value) {
        Feature feature = Feature.newBuilder().setStringValue(value).build();
        target.put(key, FeatureList.newBuilder().addFeature(feature).build());
    }

    private static Map<String, Long> currentDateInfo() {
        LocalDateTime now = LocalDateTime.now();
        Map<String, Long> info = new HashMap<>();
        info.put("month", (long) now.getMonthValue());
        info.put("week", (long) now.getDayOfWeek().getValue());
        info.put("day", (long) now.getDayOfMonth());
        info.put("hour", (long) now.getHour());
        info.put("minute", (long) now.getMinute());
        return info;
    }

    private static String toStringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
```

### A.2 配置对象

```java
package your.package.recall;

public class ModelPredictConfig {

    private String modelKey = ModelPredictEmbeddingService.DEFAULT_MODEL_KEY;
    private String clusterId = ModelPredictEmbeddingService.DEFAULT_CLUSTER_ID;
    private String policy = ModelPredictEmbeddingService.DEFAULT_POLICY;
    private boolean doubleFlow = true;
    private String deploymentEnv;

    public String getModelKey() {
        return modelKey;
    }

    public void setModelKey(String modelKey) {
        this.modelKey = modelKey;
    }

    public String getClusterId() {
        return clusterId;
    }

    public void setClusterId(String clusterId) {
        this.clusterId = clusterId;
    }

    public String getPolicy() {
        return policy;
    }

    public void setPolicy(String policy) {
        this.policy = policy;
    }

    public boolean isDoubleFlow() {
        return doubleFlow;
    }

    public void setDoubleFlow(boolean doubleFlow) {
        this.doubleFlow = doubleFlow;
    }

    public String getDeploymentEnv() {
        return deploymentEnv;
    }

    public void setDeploymentEnv(String deploymentEnv) {
        this.deploymentEnv = deploymentEnv;
    }
}
```

### A.3 模型名解析接口

旧代码是 `SpringContextUtils.getBean("jimClient3")` 后调用 `cluster.get(modelLookupKey)`。新框架可以抽象成下面的接口：

```java
package your.package.recall;

public interface ModelNameResolver {
    String resolve(String clusterId, String modelLookupKey);
}
```

如果新服务仍然直接依赖 JimDB client，可以这样适配：

```java
package your.package.recall;

import com.jd.jim.cli.Cluster;

import java.util.Map;

public class JimdbModelNameResolver implements ModelNameResolver {

    private final Map<String, Cluster> clusters;

    public JimdbModelNameResolver(Map<String, Cluster> clusters) {
        this.clusters = clusters;
    }

    @Override
    public String resolve(String clusterId, String modelLookupKey) {
        Cluster cluster = clusters.get(clusterId);
        if (cluster == null) {
            return null;
        }
        return cluster.get(modelLookupKey);
    }
}
```

### A.4 Proxy 注册表接口

旧代码是从 `ranker_proxy_conf` 加载配置后维护 `modelName -> JsfConsumerBean -> Proxy`。新框架可以只暴露这个最小接口：

```java
package your.package.recall;

import com.jd.NineNService.Proxy;

public interface ProxyRegistry {
    Proxy getProxy(String modelName);
}
```

如果新服务仍然使用 JSF `ConsumerConfig`，可以用下面的抽象实现：

```java
package your.package.recall;

import com.jd.NineNService.Proxy;
import com.jd.jsf.gd.config.ConsumerConfig;
import com.jd.jsf.gd.registry.RegistryFactory;

import java.util.HashMap;
import java.util.Map;

public class RankerProxyConfRegistry implements ProxyRegistry {

    private final Map<String, Proxy> proxyMap = new HashMap<>();

    public synchronized void load(Map<String, Map<String, String>> envRankerProxyConf) {
        for (Map.Entry<String, Map<String, String>> entry : envRankerProxyConf.entrySet()) {
            String modelName = entry.getKey();
            Map<String, String> conf = entry.getValue();

            ConsumerConfig<Proxy> consumerConfig = new ConsumerConfig<>();
            consumerConfig.setId(conf.get("id"));
            consumerConfig.setInterfaceId(conf.get("interface"));
            consumerConfig.setAlias(conf.get("alias"));
            consumerConfig.setProtocol(conf.get("protocol"));
            consumerConfig.setSerialization(conf.get("serialization"));
            consumerConfig.setTimeout(Integer.parseInt(conf.get("timeout")));
            consumerConfig.setRegistry(RegistryFactory.getRegistryConfigs());

            proxyMap.put(modelName, consumerConfig.refer());
        }
    }

    @Override
    public Proxy getProxy(String modelName) {
        return proxyMap.get(modelName);
    }
}
```

### A.5 返回对象

```java
package your.package.recall;

import java.util.ArrayList;
import java.util.List;

public class ModelPredictResult {

    private final String modelName;
    private final List<Float> queries;
    private final String errorMessage;

    public ModelPredictResult(String modelName, List<Float> queries, String errorMessage) {
        this.modelName = modelName;
        this.queries = queries == null ? new ArrayList<>() : queries;
        this.errorMessage = errorMessage;
    }

    public static ModelPredictResult empty(String errorMessage) {
        return new ModelPredictResult(null, new ArrayList<>(), errorMessage);
    }

    public String getModelName() {
        return modelName;
    }

    public List<Float> getQueries() {
        return queries;
    }

    public String getErrorMessage() {
        return errorMessage;
    }
}
```

### A.6 新框架调用示例

```java
package your.package.recall;

import java.util.HashMap;
import java.util.Map;

public class ModelPredictExample {

    public void run(ModelNameResolver modelNameResolver, ProxyRegistry proxyRegistry) {
        ModelPredictConfig config = new ModelPredictConfig();
        config.setModelKey("kuaiformer-home-floor-fd");
        config.setClusterId("jimClient3");
        config.setDoubleFlow(true);
        config.setDeploymentEnv("ht");

        ModelPredictEmbeddingService service =
                new ModelPredictEmbeddingService(modelNameResolver, proxyRegistry, config);

        Map<String, Object> request = new HashMap<>();
        request.put("pin", "someUserPin");
        request.put("requestId", "someRequestId");

        ModelPredictResult result = service.predict(request);

        // 下游 VSS 读取 request.get("queries")，或直接读取 result.getQueries()
        Object queries = request.get("queries");
    }
}
```

### A.7 外部依赖 import 汇总

如果新框架继续沿用当前 9n/JSF/JimDB 依赖，核心 import 至少包括：

```java
import com.google.protobuf.ByteString;
import com.jd.NineNService.Proxy;
import com.jd.jim.cli.Cluster;
import com.jd.jsf.gd.config.ConsumerConfig;
import com.jd.jsf.gd.registry.RegistryFactory;
import com.jd.jsf.gd.util.RpcContext;
import org.apache.commons.lang3.StringUtils;
import org.jd.di.ai9n.infer.ErrorCode;
import org.jd.di.ai9n.infer.Feature;
import org.jd.di.ai9n.infer.FeatureList;
import org.jd.di.ai9n.infer.FeatureLists;
import org.jd.di.ai9n.infer.FeatureServiceRequest;
import org.jd.di.ai9n.infer.IDType;
import org.jd.di.ai9n.infer.Identity;
import org.jd.di.ai9n.infer.PredictorResponse;
import org.jd.di.ai9n.infer.RawFeature;
import org.jd.di.ai9n.infer.RequestHeader;
```

纯 Java 标准库 import：

```java
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
```

如果新框架不使用旧的 Spring graph 容器，则不需要迁移这些旧框架 import：

```java
import com.jd.ninen.graphengine.common.BaseOperator;
import com.jd.ninen.graphengine.common.GraphContext;
import com.jd.ninen.graphengine.common.NodeAttr;
import com.jd.ninen.util.SpringContextUtils;
import com.jd.ninen.util.RecallRequestUtil;
```

---

## 1. 从请求里拿 `pin`

### 相关代码

文件：`ModelPredictOp.java`

```java
Map<String, Object> tempParam = RecallRequestUtil.getRequestMap(graphContext.getRequestObj());
String pin = ConvertUtil.toStr(tempParam.get("pin"));
if (StringUtils.isBlank(pin)) {
    logger.warn("modelPredictOp pin is null");
    return;
}
```

### 行为说明

- `ModelPredictOp` 执行时先从 `GraphContext.requestObj` 中取出请求参数 map。
- 然后读取 key 为 `pin` 的字段。
- `pin` 为空或空白字符串时直接返回，不会调用模型，也不会写出 `queries`。

### 内部依赖

文件：`RecallRequestUtil.java`

```java
public static Map<String, Object> getRequestMap(Object requestObj) {
    if (requestObj instanceof Map) {
        HashMap<String, Object> tempMap = new HashMap<>(16);
        ((Map<?, ?>) requestObj).forEach((k, v) -> tempMap.put(ConvertUtil.toStr(k), ConvertUtil.toStr(v)));
        return tempMap;
    } else if (requestObj instanceof RequestContext) {
        return Maps.newHashMap(((RequestContext) requestObj).getNormalParams());
    } else if (requestObj instanceof JSONObject) {
        JSONObject json = (JSONObject) requestObj;
        HashMap<String, Object> tempMap = new HashMap<>(16);
        json.forEach((k, v) -> tempMap.put(k, ConvertUtil.toStr(v)));
        return tempMap;
    }
    return Collections.emptyMap();
}
```

`getRequestMap` 支持三类请求对象：

| requestObj 类型 | 处理方式 |
|---|---|
| `Map` | 转成新 `HashMap`，key/value 都转字符串 |
| `RequestContext` | 拷贝 `normalParams` |
| `JSONObject` | 转成新 `HashMap`，value 转字符串 |

迁移时至少需要保证请求中有 `pin`，且语义等同于当前服务里的用户账号标识。

---

## 2. 读取 `requestId`，作为 `sessionId`

### 相关代码

文件：`ModelPredictOp.java`

```java
ProxyParam proxyParam = modelProxyService.build9nProxyParam(tempParam, Lists.newArrayList(), modelName);
```

文件：`ModelProxyService.java`

```java
String requestId = (String) param.get("requestId");

RequestHeader requestHeader = RequestHeader.newBuilder()
        .setModelName(modelName)
        .setSessionId(requestId)
        .build();
```

### 行为说明

- `requestId` 不是在 `ModelPredictOp` 中直接使用，而是在 `ModelProxyService.build9nProxyParam` 中读取。
- 它会被写入 `RequestHeader.sessionId`。
- 代码注释说明该字段用于 featuredump。

### 内部依赖

- `ModelPredictOp` 将 `tempParam` 原样传给 `ModelProxyService.build9nProxyParam`。
- `ModelProxyService` 假设 `param.get("requestId")` 可以强转为 `String`。

迁移时建议保持：

```text
requestId -> RequestHeader.sessionId
```

如果新服务没有 featuredump 需求，也建议保留该字段，避免模型侧链路依赖 sessionId 做日志、排查或特征 dump。

---

## 3. 根据 `modelKey + deploymentEnv + doubleFlow` 拼查找 key

### 相关代码

文件：`ModelPredictOp.java`

初始化：

```java
predictConf.setModelkey(ConvertUtil.toStr(nodeAttr.getAttr(RecallConstant.MP_MODEL_KEY)));
predictConf.setClusterId(ConvertUtil.toStr(nodeAttr.getAttr(RecallConstant.MP_CLUSTER_ID), DEFAULT_CLUSTER_ID));
predictConf.setPolicy(ConvertUtil.toStr(nodeAttr.getAttr(MODEL_PREDICT_POLICY_KEY), DEFAULT_POLICY));
predictConf.setDoublFlow(ConvertUtil.toBool(nodeAttr.getAttr(EMBEDDING_DOUBLE_FLOW), true));
Properties properties = FileUtils.readPropertiesFile(RecallConstant.MP_APPLICATION_PROPERITIES);
predictConf.setEnv(properties.getProperty(RecallConstant.MP_DEPLOY_ENV));
```

执行：

```java
String model = null;
if (predictConf.isDoublFlow()) {
    model = String.format("%s_%s", predictConf.getModelkey(), predictConf.getEnv());
} else {
    model = predictConf.getModelkey();
}
```

### 行为说明

该节点会从 graph 节点属性和 `application.properties` 初始化这些值：

| 字段 | 来源 | 默认值 | 当前 graph 里的值 |
|---|---|---|---|
| `modelKey` | `nodeAttr.getAttr("modelKey")` | 无 | `kuaiformer-home-floor-fd` |
| `clusterId` | `nodeAttr.getAttr("clusterId")` | `jimClient3` | 未配置，走默认 |
| `policy` | `nodeAttr.getAttr("policy")` | `modelProxyService` | 未配置，走默认 |
| `doubleFlow` | `nodeAttr.getAttr("doubleFlow")` | `true` | 未配置，走默认 |
| `deploymentEnv` | `application.properties` 的 `deploymentEnv` | 无 | 由运行环境决定 |

如果 `doubleFlow=true`，查找 key 是：

```text
kuaiformer-home-floor-fd_${deploymentEnv}
```

如果 `doubleFlow=false`，查找 key 是：

```text
kuaiformer-home-floor-fd
```

### 内部依赖

文件：`RecallConstant.java`

```java
public static final String MP_MODEL_KEY = "modelKey";
public static final String MP_MODEL_NAME = "modelName";
public static final String MP_APPLICATION_PROPERITIES = "application.properties";
public static final String MP_DEPLOY_ENV = "deploymentEnv";
public static final String MP_CLUSTER_ID = "clusterId";
public static final String EMBEDDING_DOUBLE_FLOW = "doubleFlow";
```

文件：`PredictConf.java`

```java
private String modelkey;
private String env;
private String clusterId;
private boolean doublFlow;
private String policy;
```

迁移时需要确认新服务从哪里获得 `deploymentEnv`。当前代码同时依赖：

- `application.properties`，供 `ModelPredictOp` 读取；
- Spring `@Value("${deploymentEnv}")`，供 `DuccListener` 和 `LoadConsumerUtils` 读取。

---

## 4. 从 `jimClient3` 中拿真实 `modelName`

### 相关代码

文件：`ModelPredictOp.java`

```java
Cluster cluster = (Cluster) SpringContextUtils.getBean(predictConf.getClusterId());
String modelName = cluster.get(model);
if (StringUtils.isBlank(modelName)) {
    logger.error("modelName is null,modelKey=:{}", model);
    return;
}
```

### 行为说明

- 默认 `clusterId` 是 `jimClient3`。
- 实际执行时通过 Spring 容器获取名为 `jimClient3` 的 `Cluster` bean。
- 再用上一步拼出来的 `model` 作为 key 调用 `cluster.get(model)`。
- 如果取不到真实 `modelName`，节点直接返回，不调用模型。

### 内部依赖

文件：`dataConfig.xml`

```xml
<bean id="jimClient3" class="com.jd.jim.cli.ReloadableJimClientFactoryBean">
    <property name="jimUrl" value="jim://2766890231731889723/23653"/>
    <property name="configId" value="3" />
    <property name="ioThreadPoolSize" value="2"/>
    <property name="requestQueueSize" value="50000"/>
</bean>
```

迁移时需要保留一层等价映射：

```text
model lookup key -> real modelName
```

例如：

```text
kuaiformer-home-floor-fd_${deploymentEnv} -> ${realModelName}
```

这个真实 `modelName` 后面会同时用于：

- `RequestHeader.modelName`
- 从 `LoadConsumerUtils.proxyMap` 查 JSF proxy
- 写入请求上下文的 `modelName`

---

## 5. 按 `ModelProxyService` 的格式构造 `FeatureServiceRequest`

### 相关代码

文件：`ModelPredictOp.java`

```java
tempParam.put(RecallConstant.MP_MODEL_NAME, modelName);
ModelProxyService modelProxyService = PolicyManager.getInstance().getModelProxyService(predictConf.getPolicy());
ProxyParam proxyParam = modelProxyService.build9nProxyParam(tempParam, Lists.newArrayList(), modelName);
```

文件：`PolicyManager.java`

```java
@Autowired
private Map<String, ModelProxyService> modelProxyServiceMap;

public ModelProxyService getModelProxyService(String policyName){
    ModelProxyService modelProxyService = modelProxyServiceMap.get(policyName);
    if (modelProxyService == null){
        throw new BusinessException(1, error);
    }
    return modelProxyService;
}
```

默认 `policy` 是：

```text
modelProxyService
```

也就是 Spring bean `ModelProxyService`。

### 请求构造代码

文件：`ModelProxyService.java`

```java
String pin = (String) param.get("pin");
String requestId = (String) param.get("requestId");
Map<String, Long> dateInfos = getCurrentDateInfo();
```

构造 common 特征：

```java
for (String liveCommon : COMMON_KEY_DATA) {
    commonFeatureMap.put(liveCommon, FeatureList.newBuilder()
            .addAllFeature(Lists.newArrayList(Feature.newBuilder()
                    .setInt64Value(dateInfos.getOrDefault(liveCommon, 1L)).build()))
            .build());
}

for (String defaultCommon : COMMON_KEY_DEFAULT) {
    commonFeatureMap.put(defaultCommon, FeatureList.newBuilder()
            .addAllFeature(Lists.newArrayList(Feature.newBuilder()
                    .setInt64Value(0L).build()))
            .build());
}

commonFeatureMap.put(COMMON_KEY_PIN, FeatureList.newBuilder()
        .addAllFeature(Lists.newArrayList(Feature.newBuilder()
                .setStringValue(pin).build()))
        .build());
```

构造 item 特征：

```java
List<Feature> itemLists = Lists.newArrayList();
itemLists.add(Feature.newBuilder().setInt64Value(0).build());
map.put(ITEM_KEY_CMTID, FeatureList.newBuilder().addAllFeature(itemLists).build());
```

构造 `RawFeature`：

```java
RawFeature rawFeature = RawFeature.newBuilder()
        .setItems(FeatureLists.newBuilder().putAllFeatureList(map).build())
        .setCommon(FeatureLists.newBuilder().putAllFeatureList(commonFeatureMap).build())
        .build();
```

构造 `Identity`：

```java
List<IDType> idTypes = Lists.newArrayList();
idTypes.add(IDType.newBuilder().setInt64Id(0).build());
Identity identity = Identity.newBuilder()
        .setUserPin(pin.toLowerCase())
        .addAllItemIds(idTypes)
        .build();
```

构造 `RequestHeader`：

```java
RequestHeader requestHeader = RequestHeader.newBuilder()
        .setModelName(modelName)
        .setSessionId(requestId)
        .build();
```

构造最终 `FeatureServiceRequest`：

```java
FeatureServiceRequest featureServiceRequest = FeatureServiceRequest.newBuilder()
        .setHeader(requestHeader)
        .setIdentity(identity)
        .setRawFeature(ByteString.copyFrom(rawFeature.toByteArray()))
        .build();
ProxyParam proxyParam = new ProxyParam();
proxyParam.setFeatureServiceRequest(featureServiceRequest);
return proxyParam;
```

### 特征字段汇总

常量定义在 `ModelProxyService.java`：

```java
COMMON_KEY_DATA = ["week", "month", "day", "hour", "minute"]
COMMON_KEY_DEFAULT = ["pit_index", "page_id"]
COMMON_KEY_PIN = "user_log_acct"
ITEM_KEY_CMTID = "cmt_id"
```

最终构造出的 `FeatureServiceRequest` 内容：

| 区域 | 字段 | 类型/值 |
|---|---|---|
| header | `modelName` | 第 4 步查到的真实模型名 |
| header | `sessionId` | 请求参数 `requestId` |
| identity | `userPin` | `pin.toLowerCase()` |
| identity | `itemIds` | `[0]` |
| rawFeature.common | `week` | 当前周几 |
| rawFeature.common | `month` | 当前月份 |
| rawFeature.common | `day` | 当前日期 |
| rawFeature.common | `hour` | 当前小时 |
| rawFeature.common | `minute` | 当前分钟 |
| rawFeature.common | `pit_index` | `0` |
| rawFeature.common | `page_id` | `0` |
| rawFeature.common | `user_log_acct` | `pin` |
| rawFeature.items | `cmt_id` | `0` |

时间特征来自：

```java
public static Map<String, Long> getCurrentDateInfo() {
    DateTime dateTime = new DateTime();
    info.put(MONTH, (long) dateTime.getMonthOfYear());
    info.put(WEEK, (long) dateTime.getDayOfWeek());
    info.put(DAY, (long) dateTime.getDayOfMonth());
    info.put(HOUR, (long) dateTime.getHourOfDay());
    info.put(MINUTE, (long) dateTime.getMinuteOfHour());
    return info;
}
```

迁移时需要特别注意：这里没有使用 graph 里的 `dimension='sku'` 构造请求特征。`dimension` 对 `ModelPredictOp` 本体没有实际代码逻辑。

---

## 6. 从 `ranker_proxy_conf` 对应配置拿 `modelName` 的 JSF proxy

### Bean 名称

文件：`LoadConsumerUtisConfigureation.java`

```java
public static final String RANKER_PROXY_CONF_STR = "rankerProxyConf";

@Bean(name = RANKER_PROXY_CONF_STR)
public LoadConsumerUtils loadConsumerUtils() {
    return new LoadConsumerUtils();
}
```

`ModelPredictOp` 中使用：

```java
LoadConsumerUtils loadConsumerUtils =
        SpringContextUtils.getBean(RANKER_PROXY_CONF_STR, LoadConsumerUtils.class);
```

### DUCC 配置监听

文件：`DuccListener.java`

```java
@LafValue("ranker_proxy_conf")
public void on9nProxyConf(String jsonString) {
    JSONObject jsonObject = JSONObject.parseObject(jsonString);
    Map<String, Map<String, Map<String, String>>> rankerProxyConfTmp =
            objectMapper.readValue(jsonObject.toJSONString(), HashMap.class);
    rankerProxyConf = rankerProxyConfTmp;
    Map<String, Map<String, String>> n9ProxyConfSingle = rankerProxyConf.get(deploymentEnv);
    loadConsumerUtils.loadJsfConsumer(n9ProxyConfSingle);
}
```

### 配置结构

`ranker_proxy_conf` 的结构按环境分层：

```text
ranker_proxy_conf
  -> deploymentEnv
    -> modelName
      -> id
      -> interface
      -> alias
      -> protocol
      -> serialization
      -> timeout
```

例如逻辑结构是：

```json
{
  "ht": {
    "real-model-name": {
      "id": "...",
      "interface": "...",
      "alias": "...",
      "protocol": "...",
      "serialization": "...",
      "timeout": "..."
    }
  }
}
```

### 加载到 `proxyMap`

文件：`LoadConsumerUtils.java`

```java
private Map<String, JsfConsumerBean> proxyMap = Maps.newConcurrentMap();

public synchronized void loadJsfConsumer(Map<String, Map<String, String>> config) {
    for (Map.Entry<String, Map<String, String>> entry : config.entrySet()) {
        String modelName = entry.getKey();
        Map<String, String> modelConfig = entry.getValue();
        JsfConsumerBean jsfConsumerBean = new JsfConsumerBean(
                modelConfig.get(ID),
                modelConfig.get(INTERFACE),
                modelConfig.get(ALIAS),
                modelConfig.get(PROTOCOL),
                modelConfig.get(SERIALIZATION),
                modelConfig.get(TIMEOUT));
        proxyMap.put(modelName, jsfConsumerBean);
    }
}
```

实际代码中还包含复用相同 `interface + alias + protocol` 的 consumer、更新旧 consumer、关闭废弃 consumer 等逻辑。迁移时最少需要保留：

```text
real modelName -> JsfConsumerBean / Proxy client
```

### JSF consumer 创建

文件：`JsfConsumerBean.java`

```java
ConsumerConfig<Proxy> consumerConfig = new ConsumerConfig<>();
consumerConfig.setId(this.id);
consumerConfig.setInterfaceId(jsfInterface);
consumerConfig.setAlias(alias);
consumerConfig.setProtocol(protocol);
consumerConfig.setSerialization(serialization);
consumerConfig.setTimeout(Integer.parseInt(timeout));
consumerConfig.setRegistry(RegistryFactory.getRegistryConfigs());
this.modelProxy = consumerConfig.refer();
```

迁移时要保证新服务能通过相同配置找到同一个 9n proxy 服务。

---

## 7. 调用 `ProxyService.Proxy`

### 相关代码

文件：`ModelProxyService.java`

```java
public ProxyResponse invoke9nProxy(LoadConsumerUtils loadConsumerUtils,
                                   ProxyParam proxyParam,
                                   String modelName) {
    ProxyResponse proxyResponse = new ProxyResponse();
    Object featureServiceRequest = proxyParam.getFeatureServiceRequest();
    Map<String, JsfConsumerBean> proxyMap = loadConsumerUtils.getProxyMap();
    JsfConsumerBean currentBean = proxyMap.get(modelName);
```

空值校验：

```java
if (null == modelName || proxyMap == null || featureServiceRequest == null || currentBean == null) {
    proxyResponse.setModelResponse(modelResponse);
    throw new BusinessException(1, "empty params");
}
```

取 proxy 并调用：

```java
Proxy service = currentBean.getModelProxy();
RpcContext.getContext().setAttachment(".pbinfo.jd.di.ai9n.infer.ProxyService", "org.jd.di.ai9n.infer.");

if (featureServiceRequest instanceof ProxyServiceRequestV1) {
    modelResponse = service.ProxyV1((ProxyServiceRequestV1) featureServiceRequest);
} else {
    modelResponse = service.Proxy((FeatureServiceRequest) featureServiceRequest);
}
```

响应码校验：

```java
if (!Objects.equals(modelResponse.getHeader().getErrorCode(), ErrorCode.OK)
        && !Objects.equals(modelResponse.getHeader().getErrorCode(), ErrorCode.ERROR_PARTIAL_FAILED)) {
    throw new BusinessException(1, "invoke proxy fail");
}
```

### 行为说明

本节点通过 `build9nProxyParam` 构造的是 `FeatureServiceRequest`，所以实际走的是：

```java
service.Proxy((FeatureServiceRequest) featureServiceRequest)
```

只有当请求对象是 `ProxyServiceRequestV1` 时才会走 `ProxyV1`，当前 `ModelPredictOp + ModelProxyService` 默认链路不是这种情况。

允许的模型响应状态：

| ErrorCode | 是否接受 |
|---|---|
| `OK` | 接受 |
| `ERROR_PARTIAL_FAILED` | 接受 |
| 其他 | 抛异常 |

`ModelPredictOp` 外层会捕获异常：

```java
try {
    ...
} catch (Exception e) {
    logger.error("invoke9nProxy error,{}", e.getMessage());
}
```

因此模型调用失败时不会向外抛出中断整个 graph 的异常，但不会产生有效 `queries`。

---

## 8. 取 `output(0).tensor.floatValList`

### 相关代码

文件：`ModelPredictOp.java`

```java
ProxyResponse proxyResponse = modelProxyService.invoke9nProxy(loadConsumerUtils, proxyParam, modelName);
if (proxyResponse.getModelResponse().getOutput(0) != null) {
    List<Float> queries = proxyResponse.getModelResponse()
            .getOutput(0)
            .getTensor()
            .getFloatValList();
    RecallRequestUtil.addParamToRequestMap(graphContext, RecallConstant.MP_EMBEDDING_QUERIES, queries);
    tempParam.put(RecallConstant.MP_EMBEDDING_QUERIES, queries);
}
```

### 输出字段

文件：`RecallConstant.java`

```java
public static final String QUERY_VECTOR = "queries";
public static final String MP_EMBEDDING_QUERIES = "queries";
```

最终写回请求上下文：

```text
queries = List<Float>
```

同时也会写：

```text
modelName = real modelName
```

`modelName` 写入的是 `tempParam`，如果 `requestObj` 是 `Map` 或 `JSONObject`，`tempParam` 是副本，因此它主要用于当前节点后续日志/上报；`queries` 会通过 `RecallRequestUtil.addParamToRequestMap` 写回原始请求上下文，供下游节点读取。

### 下游消费

文件：`DynamicSearcherVSSRecallOp.java`

```java
Object queryObj = tempParam.get(QUERY_VECTOR);
if (!(queryObj instanceof List<?>)) {
    log.warn("QUERY_VECTOR is null or not a List.");
    return new float[0];
}
```

后续会把 `queries` 转成 `float[]`，并校验长度是否是 `embedding_dim` 的整数倍：

```java
if (floatArray.length % dim != 0) {
    log.error("The length of the result ({}) is not a multiple of dim ({}).", floatArray.length, dim);
}
```

当前 graph 下游配置：

```groovy
embedding_dim='128'
```

因此迁移后需要保证模型输出的 `queries` 长度通常为 `128`，或多 query 场景下为 `N * 128`。

---

## 9. 迁移实现契约

如果把这段逻辑迁移成新服务，可以抽象成如下接口契约。

### 输入

必需：

```json
{
  "pin": "user pin",
  "requestId": "request id",
  "modelKey": "kuaiformer-home-floor-fd",
  "deploymentEnv": "current env"
}
```

可选/配置：

```json
{
  "clusterId": "jimClient3",
  "doubleFlow": true,
  "policy": "modelProxyService"
}
```

### 处理

```text
1. 校验 pin，空则直接返回空结果或不输出 queries
2. modelLookupKey = doubleFlow ? modelKey + "_" + deploymentEnv : modelKey
3. modelName = jimClient3.get(modelLookupKey)
4. 按 ModelProxyService 格式构造 FeatureServiceRequest
5. proxy = ranker_proxy_conf[deploymentEnv][modelName] 对应的 JSF proxy
6. response = proxy.Proxy(featureServiceRequest)
7. 校验 response.header.errorCode in [OK, ERROR_PARTIAL_FAILED]
8. queries = response.output[0].tensor.floatValList
```

### 输出

```json
{
  "modelName": "real model name",
  "queries": [0.0, 0.1, "..."]
}
```

`queries` 是和下游 VSS 召回的强契约字段，字段名不能随意改。

---

## 10. 内部依赖清单

### 强依赖

这些是迁移逻辑必须等价实现或替换的依赖：

| 依赖 | 当前代码 | 迁移要求 |
|---|---|---|
| 请求参数读取 | `RecallRequestUtil.getRequestMap` | 能拿到 `pin`、`requestId` |
| 模型 lookup key 拼接 | `ModelPredictOp` | 对齐 `doubleFlow` 和 `deploymentEnv` 逻辑 |
| 模型名映射 | `jimClient3.get(modelLookupKey)` | 保留等价配置源 |
| 特征请求构造 | `ModelProxyService.build9nProxyParam` | 保持字段名、类型和值一致 |
| proxy 配置 | `ranker_proxy_conf` + `DuccListener` | 能按 `deploymentEnv/modelName` 找到 JSF 配置 |
| proxy client | `LoadConsumerUtils.proxyMap` + `JsfConsumerBean` | 能调用同一个 9n Proxy 服务 |
| 模型响应解析 | `output(0).tensor.floatValList` | 保持解析位置一致 |
| 下游字段 | `queries` | 字段名和值类型保持一致 |

### 弱依赖

这些影响监控、日志或 graph 运行环境，但不是生成 `queries` 的核心逻辑：

| 依赖 | 用途 |
|---|---|
| `StargazeClientManager.initConf/reportMap` | 观星上报 |
| `PFTracing` | 链路追踪 |
| `SpringContextUtils` | 当前服务内拿 Spring bean |
| `ConvertUtil` | 类型转换 |
| `FileUtils.readPropertiesFile` | 读取 `application.properties` |

---

## 11. 需要特别注意的差异点

1. `dimension='sku'` 在 `ModelPredictOp` 本体中没有被读取。
   - graph 配了 `dimension`，但代码只使用 `modelKey`、`clusterId`、`policy`、`doubleFlow` 等字段。
   - `dimension='sku'` 更多是图配置语义，不参与模型请求构造。

2. `modelName` 不是 `modelKey`。
   - `modelKey` 是 graph 配置。
   - `modelLookupKey` 是 `modelKey + "_" + deploymentEnv`。
   - `modelName` 是从 `jimClient3` 查询出来的真实模型名。

3. `ranker_proxy_conf` 是按真实 `modelName` 找 proxy。
   - 第 4 步查出来的 `modelName` 必须能在 `LoadConsumerUtils.proxyMap` 中找到。

4. 当前默认 `ModelProxyService` 的特征非常少。
   - 只包含时间、`pit_index/page_id`、`user_log_acct` 和 `cmt_id=0`。
   - 不包含 SKU 列表，也不包含 graph 中 `dimension='sku'` 对应的 item 特征。

5. 模型失败不会抛出到 graph 外层。
   - `ModelPredictOp` 捕获异常后只打日志。
   - 下游如果拿不到 `queries`，VSS 会得到空向量，召回结果通常为空或异常降级。

6. `queries` 是请求上下文 side effect。
   - `ModelPredictOp` 没有通过 `setOutput` 输出 `RecallResult`。
   - 它的核心产物是往请求上下文写入 `queries`。
