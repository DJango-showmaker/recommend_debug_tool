package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.disctask.bff.client.domain.task.enums.InteractiveActivitySourceEnum;
import com.jd.disctask.bff.client.domain.task.request.ActivityCoinLayerParam;
import com.jd.disctask.bff.client.domain.task.result.ActivityCoinTagDto;
import com.jd.disctask.bff.client.service.ActivityCoinLayerService;
import com.jd.disctask.bff.common.color.ClientInfo;
import com.jd.disctask.bff.common.result.Result;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.es.BasicRecallDataSourceFactory;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RecallMonitorUtils;
import com.jd.gie.content.recall.basic.operator.utils.RequestUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.operators.JimDbConfig;
import com.jd.gie.framework.common.config.operators.JsfConfig;
import com.jd.gie.framework.common.mertrics.MertricHolder;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.jim.cli.Cluster;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
public class ActivityCoinLayerProcessor extends FlowProcessor {

    private static final String REQUEST_UMP_KEY = "recall.basic.activity.coin.layer.request";

    private static final String EMPTY_RESULT_UMP_KEY = "recall.basic.activity.coin.layer.empty";

    private static final int TYPE_VIDEO = 1;

    private static final int TYPE_LIVE = 2;

    private static final String POOL_VALUE = "lucky_money_pool";

    private static final String LIVE_POOL_VALUE = "lucky_money_live";

    private static final String CONTENT_TYPE_VIDEO = "300";

    private static final String CONTENT_TYPE_LIVE = "200";

    private String poolName;

    private String jsfDataSource;

    private String jimId;

    private String redisKey;

    private String liveJimId;

    private String liveRedisKey;

    private String matchName;

    private Integer matchPriority;

    private Map<String, Object> rowConfig;

    @Getter
    @Setter
    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        if (vertex.getAnonymousEmitSize() > 0) {
            vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        }
        else {
            vertex.getNamedEmit(0).declareType(MaterialItems.class);
        }
        return true;
    }

    @Override
    protected ProcessorType getProcessorType() {
        return ProcessorType.RECALL;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig commonRecallConfig) {
        super.doInitProcessorConfig(processorConfig, commonRecallConfig);
        poolName = (String) processorConfig.getOrDefault("poolName", "joy_video_pool_id");
        jsfDataSource = (String) processorConfig.get("jsfDataSource");
        jimId = (String) processorConfig.get("jimId");
        redisKey = (String) processorConfig.getOrDefault("redisKey", "recall_default_v6_953_video_0");
        liveJimId = (String) processorConfig.get("liveJimId");
        liveRedisKey = (String) processorConfig.getOrDefault("liveRedisKey", "living_liveroom_list_186_0");
        matchName = (String) processorConfig.get(ConstantsConfig.MATCH_NAME);
        matchPriority = (Integer) processorConfig.get("matchPriority");
        rowConfig = (Map<String, Object>) processorConfig.get("rowConfig");
        return processorConfig;
    }

    @Override
    protected int doProcess() {
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);

        String poolId = RequestUtils.getProcessContextValue(processContext, poolName)
            .map(Object::toString)
            .orElse(null);
        if (StringUtils.isBlank(poolId)) {
            LogUtil.info("poolId is null");
            return emitEmptyResult();
        }

        int type = resolveType(poolId);
        if (type < 0) {
            LogUtil.info("unrecognized poolId type, poolId={}", poolId);
            return emitEmptyResult();
        }

        String pin = processContext.getRequest().getPin();
        String uuid = processContext.getRequest().getUuid();
        String client = RequestUtils.getProcessContextValue(processContext, "client")
            .map(Object::toString)
            .orElse(null);
        String clientVersion = RequestUtils.getProcessContextValue(processContext, "clientVersion")
            .map(Object::toString)
            .orElse(null);
        if (StringUtils.isBlank(pin) || StringUtils.isBlank(uuid) || StringUtils.isBlank(client)
                || StringUtils.isBlank(clientVersion)) {
            LogUtil.info("missing required params, pin={}, uuid={}, client={}, clientVersion={}", pin, uuid, client,
                    clientVersion);
            return emitEmptyResult();
        }

        ActivityCoinLayerService service = getJsfService();
        if (service == null) {
            LogUtil.error("activityCoinLayerService is null");
            return emitEmptyResult();
        }

        ActivityCoinTagDto dto = queryCoinTag(service, type, pin, uuid, client, clientVersion);
        if (dto == null || StringUtils.isEmpty(dto.getImgUrl())) {
            LogUtil.info("coin tag result is empty, type = {}, pin={}", type, pin);
            reportEmptyResult();
            return emitEmptyResult();
        }

        BasicRecallItem item = buildRecallItem(dto, type);
        if (item == null) {
            LogUtil.info("failed to build recall item, type={}", type);
            return emitEmptyResult();
        }

        MaterialItems result = MaterialItems.fromBasicRecallItems(Collections.singletonList(item));
        return emitOutputData(result, 0, MaterialItems.class, result.getOutputCount());
    }

    private int resolveType(String poolId) {
        if (poolId.contains(POOL_VALUE)) {
            return TYPE_VIDEO;
        }
        if (poolId.contains(LIVE_POOL_VALUE)) {
            return TYPE_LIVE;
        }
        return -1;
    }

    private BasicRecallItem buildRecallItem(ActivityCoinTagDto dto, int type) {
        BasicRecallItem item = new BasicRecallItem();
        item.matchScore(1D);
        item.type(2);
        item.matchName(matchName);
        item.extData().put("luckyId", String.valueOf(dto.getId()));
        item.extData().put("imgUrl", dto.getImgUrl());
        item.extData().put("title", dto.getDescription());
        item.extData().put("stage", String.valueOf(dto.getStage()));
        item.extData().put("type", String.valueOf(type));
        item.extData().put("transparentInfo", dto.getExt());
        if (rowConfig != null && !rowConfig.isEmpty()) {
            item.extData().putAll(rowConfig);
        }
        if (matchPriority != null) {
            item.matchPriority(matchPriority);
        }

        if (type == TYPE_VIDEO) {
            if (!fillVideoFields(item, dto)) {
                return null;
            }
        }
        else if (type == TYPE_LIVE) {
            if (StringUtils.isNotBlank(dto.getContentId())) {
                item.recallItemId(dto.getContentId());
                item.extData().put("vid", dto.getContentId());
                item.poolId(LIVE_POOL_VALUE);
                item.extData().put("pool_id", LIVE_POOL_VALUE);
                item.extData().put("contentType", CONTENT_TYPE_LIVE);
            }
            else if (!fillFromLiveRedis(item)) {
                return null;
            }
        }
        return item;
    }

    private boolean fillVideoFields(BasicRecallItem item, ActivityCoinTagDto dto) {
        if (StringUtils.isNotBlank(dto.getContentId())) {
            item.recallItemId(dto.getContentId());
            item.extData().put("vid", dto.getContentId());
            item.authorId(dto.getAuthorId() != null ? dto.getAuthorId() : "0");
            item.extData().put("cid3", dto.getCid3() != null ? dto.getCid3() : "0");
            item.extData().put("skuId", dto.getSkuId() != null ? dto.getSkuId() : "0");
            item.extData().put("tag", dto.getTag() != null ? String.valueOf(dto.getTag()) : "0");
            item.extData().put("pool_id", POOL_VALUE);
            item.extData().put("contentType", CONTENT_TYPE_VIDEO);
            return true;
        }
        if (!fillFromVideoRedis(item)) {
            log.error("video redis fallback failed, redisKey={}", redisKey);
            LogUtil.error("random vid is length not 5,redisKey=:{}", redisKey);
            return false;
        }
        return true;
    }

    private ActivityCoinLayerService getJsfService() {
        Opt16<JsfConfig> jsfConfigOpt = JsonUtils.getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(),
                jsfDataSource, JsfConfig.class);
        if (!jsfConfigOpt.isPresent()) {
            LogUtil.error("failed to get jsf config, jsfDataSource={}", jsfDataSource);
            return null;
        }
        return jsfConfigOpt
            .map(config -> BasicRecallDataSourceFactory
                .<ActivityCoinLayerService>getDataSourceClient(BasicRecallDataSourceType.JSF, config))
            .orElse(null);
    }

    private ActivityCoinTagDto queryCoinTag(ActivityCoinLayerService service, int type, String pin, String uuid,
            String client, String clientVersion) {
        MertricHolder callerInfo = MertricProvider.registerInfo(RecallMonitorUtils.getEnvUmpKey(REQUEST_UMP_KEY),
                ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            ClientInfo clientInfo = new ClientInfo();
            clientInfo.setPin(pin);
            clientInfo.setUuid(uuid);
            clientInfo.setClient(client);
            clientInfo.setClientVersion(clientVersion);

            ActivityCoinLayerParam param = new ActivityCoinLayerParam();
            param.setType(type);
            param.setActivitySourceEnum(InteractiveActivitySourceEnum.SOURCE_NAV);

            Result<ActivityCoinTagDto> result = service.queryCoinTagByClientInfo(param, clientInfo);
            if (result == null || !result.isSuccess()) {
                MertricProvider.scopeFunctionError(callerInfo);
                LogUtil.warn("queryCoinTagByClientInfo failed, code={}, msg={}",
                        result != null ? result.getCode() : null, result != null ? result.getMessage() : null);
                return null;
            }
            return result.getData();
        }
        catch (Exception e) {
            MertricProvider.scopeFunctionError(callerInfo);
            LogUtil.warn("queryCoinTagByClientInfo error", e);
            return null;
        }
        finally {
            MertricProvider.scopeEnd(callerInfo);
        }
    }

    private void reportEmptyResult() {
        MertricHolder callerInfo = MertricProvider.registerInfo(RecallMonitorUtils.getEnvUmpKey(EMPTY_RESULT_UMP_KEY),
                ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()));
        MertricProvider.scopeFunctionError(callerInfo);
        MertricProvider.scopeEnd(callerInfo);
    }

    private Cluster getJimClient(String dataSource) {
        Opt16<JimDbConfig> configOpt = JsonUtils.getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(),
                dataSource, JimDbConfig.class);
        if (!configOpt.isPresent()) {
            LogUtil.error("failed to get jimdb config, dataSource={}", dataSource);
            return null;
        }
        return configOpt
            .map(config -> BasicRecallDataSourceFactory.<Cluster>getDataSourceClient(BasicRecallDataSourceType.JIMDB,
                    config))
            .orElse(null);
    }

    /**
     * Redis value format:
     * "contentId:extra,authorId,cid3,skuId,tag;contentId:extra,authorId,cid3,skuId,tag;..."
     * @return true if successfully filled content fields, false otherwise
     */
    private boolean fillFromVideoRedis(BasicRecallItem item) {
        Cluster jimClient = getJimClient(jimId);
        if (jimClient == null) {
            LogUtil.error("cluster is null");
            return false;
        }
        try {
            String value = jimClient.get(redisKey);
            if (StringUtils.isBlank(value)) {
                return false;
            }
            String[] entries = value.split(";");
            if (entries.length == 0) {
                return false;
            }
            String chosen = entries[ThreadLocalRandom.current().nextInt(entries.length)];
            String[] fields = chosen.split(",");
            if (fields.length == 5) {
                String contentId = fields[0].contains(":") ? fields[0].split(":")[0] : fields[0];
                item.recallItemId(contentId);
                item.extData().put("vid", contentId);
                item.authorId(fields[1]);
                item.extData().put("cid3", fields[2]);
                item.extData().put("skuId", fields[3]);
                item.extData().put("tag", fields[4]);
                item.poolId(POOL_VALUE);
                item.extData().put("contentType", CONTENT_TYPE_VIDEO);
                return true;
            }
            return false;
        }
        catch (Exception e) {
            LogUtil.error("read video redis error, redisKey={}", redisKey, e);
            return false;
        }
    }

    /**
     * Redis value format: "liveId1,liveId2,liveId3,..."
     * @return true if successfully filled content fields, false if Redis value is empty
     */
    private boolean fillFromLiveRedis(BasicRecallItem item) {
        Cluster jimClient = getJimClient(liveJimId);
        if (jimClient == null) {
            LogUtil.error("cluster is null");
            return false;
        }
        try {
            String value = jimClient.get(liveRedisKey);
            if (StringUtils.isBlank(value)) {
                LogUtil.error("redisKey is null,redisKey={}", liveRedisKey);
                return false;
            }
            String[] ids = value.split(",");
            if (ids.length == 0) {
                return false;
            }
            String chosenId = ids[ThreadLocalRandom.current().nextInt(ids.length)];
            item.recallItemId(chosenId);
            item.extData().put("vid", chosenId);
            item.poolId(LIVE_POOL_VALUE);
            item.extData().put("pool_id", LIVE_POOL_VALUE);
            item.extData().put("contentType", CONTENT_TYPE_LIVE);
            return true;
        }
        catch (Exception e) {
            LogUtil.error("read live redis error, liveRedisKey={}", liveRedisKey, e);
            return false;
        }
    }

    private int emitEmptyResult() {
        MaterialItems empty = new MaterialItems(Collections.emptyList());
        return emitOutputData(empty, 0, MaterialItems.class, 0);
    }

}
