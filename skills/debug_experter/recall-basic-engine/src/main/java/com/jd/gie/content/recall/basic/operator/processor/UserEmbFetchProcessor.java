package com.jd.gie.content.recall.basic.operator.processor;

import com.google.protobuf.ByteString;
import com.jd.NineNService.Proxy;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.third.es.BasicRecallDataSourceFactory;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RequestUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.operators.JimDbConfig;
import com.jd.gie.framework.common.config.operators.JsfConfig;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.jim.cli.Cluster;
import com.jd.jsf.gd.util.RpcContext;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Slf4j
public class UserEmbFetchProcessor extends FlowProcessor {

    private static final String DEFAULT_DEPLOYMENT_ENV = "prod";

    private static final int DEFAULT_EMBEDDING_DIM = 128;

    private static final String COMMON_KEY_PIN = "user_log_acct";

    private static final String ITEM_KEY_CMTID = "cmt_id";

    private static final String RPC_PBINFO_KEY = ".pbinfo.jd.di.ai9n.infer.ProxyService";

    private static final String RPC_PBINFO_VALUE = "org.jd.di.ai9n.infer.";

    private String modelKey;

    private String deploymentEnv = DEFAULT_DEPLOYMENT_ENV;

    private String modelNameDataSource;

    private String jsfDataSource;

    private int embeddingDim = DEFAULT_EMBEDDING_DIM;

    @Getter
    @Setter
    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected boolean dataSetUp() {
        // 优先 anonymous[0]，回退 named[0]
        if (vertex.getAnonymousDependencySize() > 0) {
            vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        }
        else if (vertex.getNamedDependencySize() > 0) {
            vertex.getNamedDependency(0).getTarget().declareType(ProcessContext.class);
        }
        if (vertex.getAnonymousEmitSize() > 0) {
            vertex.getAnonymousEmit(0).declareType(ProcessContext.class);
        }
        else {
            vertex.getNamedEmit(0).declareType(ProcessContext.class);
        }
        return true;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig commonRecallConfig) {
        super.doInitProcessorConfig(processorConfig, commonRecallConfig);
        modelKey = toStringValue(processorConfig.get(ConstantsConfig.MODEL_PREDICT_MODEL_KEY));
        deploymentEnv = StringUtils.defaultIfBlank(
                toStringValue(processorConfig.get(ConstantsConfig.MODEL_PREDICT_DEPLOYMENT_ENV)),
                DEFAULT_DEPLOYMENT_ENV);
        modelNameDataSource = toStringValue(processorConfig.get(ConstantsConfig.MODEL_PREDICT_MODEL_NAME_DATA_SOURCE));
        jsfDataSource = toStringValue(processorConfig.get(ConstantsConfig.MODEL_PREDICT_JSF_DATA_SOURCE));
        embeddingDim = parseEmbeddingDim(processorConfig.get(ConstantsConfig.MODEL_PREDICT_EMBEDDING_DIM));
        return processorConfig;
    }

    @Override
    protected int doProcess() {
        ProcessContext processContext = resolveProcessContext();
        if (processContext == null) {
            LogUtil.error("model predict processContext is null");
            return emitOutputData(null, 0, ProcessContext.class, 0);
        }

        try {
            List<Float> embedding = predictEmbedding(processContext);
            if (embedding != null && !embedding.isEmpty()) {
                processContext.addContextData(ConstantsConfig.USER_EMBEDDING, embedding);
            }
        }
        catch (Exception e) {
            LogUtil.error("model predict failed", e);
        }
        return emitOutputData(processContext, 0, ProcessContext.class, 1);
    }

    /**
     * 预测获取用户 embedding，供子类和自身复用
     */
    protected List<Float> predictEmbedding(ProcessContext processContext) {
        if (StringUtils.isBlank(modelKey) || StringUtils.isBlank(modelNameDataSource)
                || StringUtils.isBlank(jsfDataSource)) {
            LogUtil.error("model predict config invalid, modelKey={}, modelNameDataSource={}, jsfDataSource={}",
                    modelKey, modelNameDataSource, jsfDataSource);
            return null;
        }

        String pin = getRequestParam(processContext, "pin");
        if (StringUtils.isBlank(pin)) {
            LogUtil.info("model predict pin is blank");
            return null;
        }

        String modelLookupKey = modelKey + "_" + deploymentEnv;
        String modelName = resolveModelName(modelLookupKey);
        if (StringUtils.isBlank(modelName)) {
            LogUtil.error("model predict modelName is blank, modelLookupKey={}", modelLookupKey);
            return null;
        }

        Proxy proxy = getProxyService();
        if (proxy == null) {
            LogUtil.error("model predict proxy is null, jsfDataSource={}", jsfDataSource);
            return null;
        }

        String requestId = getRequestParam(processContext, "requestId");
        FeatureServiceRequest request = buildFeatureServiceRequest(pin, requestId, modelName);
        PredictorResponse response = invokeProxy(proxy, request);
        if (response == null) {
            return null;
        }

        List<Float> queries = extractQueries(response);
        if (queries == null || queries.isEmpty()) {
            LogUtil.info("model predict queries empty, modelName={}", modelName);
            return null;
        }
        if (embeddingDim > 0 && queries.size() % embeddingDim != 0) {
            LogUtil.error("model predict embedding size invalid, size={}, embeddingDim={}", queries.size(),
                    embeddingDim);
        }
        return queries;
    }

    private void predictAndWriteEmbedding(ProcessContext processContext) {
        List<Float> embedding = predictEmbedding(processContext);
        if (embedding != null && !embedding.isEmpty()) {
            processContext.addContextData(ConstantsConfig.USER_EMBEDDING, embedding);
        }
    }

    private String resolveModelName(String modelLookupKey) {
        Cluster jimClient = getJimClient();
        if (jimClient == null) {
            LogUtil.error("model predict jim client is null, modelNameDataSource={}", modelNameDataSource);
            return null;
        }
        try {
            return jimClient.get(modelLookupKey);
        }
        catch (Exception e) {
            LogUtil.error("model predict read modelName failed, modelLookupKey={}", modelLookupKey, e);
            return null;
        }
    }

    private Cluster getJimClient() {
        Opt16<JimDbConfig> configOpt = JsonUtils.getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(),
                modelNameDataSource, JimDbConfig.class);
        if (!configOpt.isPresent()) {
            LogUtil.error("failed to get jimdb config, dataSource={}", modelNameDataSource);
            return null;
        }
        return configOpt
            .map(config -> BasicRecallDataSourceFactory.<Cluster>getDataSourceClient(BasicRecallDataSourceType.JIMDB,
                    config))
            .orElse(null);
    }

    private Proxy getProxyService() {
        Opt16<JsfConfig> jsfConfigOpt = JsonUtils.getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(),
                jsfDataSource, JsfConfig.class);
        if (!jsfConfigOpt.isPresent()) {
            LogUtil.error("failed to get jsf config, jsfDataSource={}", jsfDataSource);
            return null;
        }
        return jsfConfigOpt
            .map(config -> BasicRecallDataSourceFactory.<Proxy>getDataSourceClient(BasicRecallDataSourceType.JSF,
                    config))
            .orElse(null);
    }

    private PredictorResponse invokeProxy(Proxy proxy, FeatureServiceRequest request) {
        try {
            RpcContext.getContext().setAttachment(RPC_PBINFO_KEY, RPC_PBINFO_VALUE);
            PredictorResponse response = proxy.Proxy(request);
            if (response == null || !response.hasHeader()) {
                LogUtil.error("model predict proxy response header empty");
                return null;
            }
            ErrorCode errorCode = response.getHeader().getErrorCode();
            if (!Objects.equals(errorCode, ErrorCode.OK)
                    && !Objects.equals(errorCode, ErrorCode.ERROR_PARTIAL_FAILED)) {
                LogUtil.error("model predict proxy failed, errorCode={}", errorCode);
                return null;
            }
            return response;
        }
        catch (Exception e) {
            LogUtil.error("model predict proxy invoke error", e);
            return null;
        }
    }

    private FeatureServiceRequest buildFeatureServiceRequest(String pin, String requestId, String modelName) {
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

        Identity identity = Identity.newBuilder()
            .setUserPin(pin.toLowerCase())
            .addItemIds(IDType.newBuilder().setInt64Id(0L).build())
            .build();

        RequestHeader requestHeader = RequestHeader.newBuilder()
            .setModelName(modelName)
            .setSessionId(StringUtils.defaultString(requestId))
            .build();

        return FeatureServiceRequest.newBuilder()
            .setHeader(requestHeader)
            .setIdentity(identity)
            .setRawFeature(ByteString.copyFrom(rawFeature.toByteArray()))
            .build();
    }

    private List<Float> extractQueries(PredictorResponse response) {
        if (response.getOutputCount() == 0 || !response.getOutput(0).hasTensor()) {
            return null;
        }
        return response.getOutput(0).getTensor().getFloatValList();
    }

    private static void putInt64Feature(Map<String, FeatureList> target, String key, long value) {
        Feature feature = Feature.newBuilder().setInt64Value(value).build();
        target.put(key, FeatureList.newBuilder().addFeature(feature).build());
    }

    private static void putStringFeature(Map<String, FeatureList> target, String key, String value) {
        Feature feature = Feature.newBuilder().setStringValue(StringUtils.defaultString(value)).build();
        target.put(key, FeatureList.newBuilder().addFeature(feature).build());
    }

    private String getRequestParam(ProcessContext processContext, String key) {
        ProcessContext.Request request = processContext.getRequest();
        if (request != null) {
            if ("pin".equals(key) && StringUtils.isNotBlank(request.getPin())) {
                return request.getPin();
            }
            if ("requestId".equals(key) && StringUtils.isNotBlank(request.getRequestId())) {
                return request.getRequestId();
            }
        }
        return RequestUtils.getProcessContextValue(processContext, key).map(Object::toString).orElse(null);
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

    private static int parseEmbeddingDim(Object value) {
        if (value == null || StringUtils.isBlank(value.toString())) {
            return DEFAULT_EMBEDDING_DIM;
        }
        try {
            int dim = Integer.parseInt(value.toString());
            return dim > 0 ? dim : DEFAULT_EMBEDDING_DIM;
        }
        catch (NumberFormatException e) {
            LogUtil.error("model predict embeddingDim config invalid, embeddingDim={}", value);
            return DEFAULT_EMBEDDING_DIM;
        }
    }

    private static String toStringValue(Object value) {
        return value == null ? null : value.toString();
    }

    @SuppressWarnings("unchecked")
    private ProcessContext resolveProcessContext() {
        // 优先 anonymous[0]
        if (vertex.getAnonymousDependencySize() > 0) {
            return vertex.getAnonymousDependency(0).getTarget().getValue(ProcessContext.class);
        }
        // 回退 named[0]
        if (vertex.getNamedDependencySize() > 0) {
            return vertex.getNamedDependency(0).getTarget().getValue(ProcessContext.class);
        }
        return vertex.getGraphContext(ProcessContext.class);
    }

    @Override
    protected ProcessorType getProcessorType() {
        return ProcessorType.CONTEXT;
    }

}
