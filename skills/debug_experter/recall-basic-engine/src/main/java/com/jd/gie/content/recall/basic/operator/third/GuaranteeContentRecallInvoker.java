package com.jd.gie.content.recall.basic.operator.third;

import com.jd.content.client.control.api.ContentControlService;
import com.jd.content.client.control.dto.ApiResult;
import com.jd.content.client.control.dto.ResData;
import com.jd.fastjson.JSON;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.data.ContentControlJsfSourceConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.mertrics.MertricHolder;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.util.*;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brDimension;

@Data
@Slf4j
public class GuaranteeContentRecallInvoker
        extends AbstractJsfInvoker<Map<String, Object>, ApiResult<List<ResData>>, MaterialItems> {

    private ContentControlJsfSourceConfig contentControlJsfSourceConfig;

    private static final Map<String /* response key */, String /* local key */> DYNAMIC_PARAMETER_MAP = new HashMap<>() {
        {
            put("xt", "weight");
            put("currentPv", "reachPV");
            put("targetPv", "goalPV");
            put("level", "level");
            put("initLevel", "initLevel");
            put("topGuarantee", "topGuarantee");
            put("strategyKind", "strategyKind");
            put("triggerModel", "triggerModel");
            put("authorLevel", "authorLevel");
            put("controlPoolId", "controlPoolId");
            put("priorityFlag", "priorityFlag");
        }
    };

    protected int defaultTimeout = 40;

    public GuaranteeContentRecallInvoker() {
        super();
    }

    public GuaranteeContentRecallInvoker(String source) {
        super(source);
    }

    public GuaranteeContentRecallInvoker(ContentControlJsfSourceConfig config) {
        super(config.getSource());
        this.contentControlJsfSourceConfig = config;
    }

    @Override
    public Map<String, Object> requestParse() {
        return buildContentControlRequest();
    }

    private List<String> getControlPoolIds(ProcessContext processContext) {
        String controlPoolId = contentControlJsfSourceConfig.getPoolName();
        List<String> controlPoolIds;
        Opt16<Object> value = RequestUtils.getProcessContextValue(processContext, controlPoolId);
        if (value.isPresent()) {
            controlPoolIds = (List<String>) value.get();
        }
        else {
            controlPoolIds = Collections.emptyList();
        }
        if (CollectionUtils.isEmpty(controlPoolIds)) {
            return null;
        }
        return controlPoolIds;
    }

    @Override
    public Opt16<ApiResult<List<ResData>>> invoke(Map<String, Object> params) {
        ContentControlService service = (ContentControlService) getService();
        return Opt16.ofNullable(sendRequest(params, service));
    }

    @Override
    public Opt16<MaterialItems> responseParse(Opt16<ApiResult<List<ResData>>> responseOpt) {
        if (!responseOpt.isPresent()) {
            LogUtil.info("response is empty!");
        }
        List<BasicRecallItem> recallItems = transRecallItems(responseOpt.map(ApiResult::getData).get());
        return Opt16.ofNullable(MaterialItems.fromBasicRecallItems(recallItems));
    }

    private Map<String, Object> buildContentControlRequest() {
        ProcessContext processContext = RequestUtils.getRequestContext();
        List<String> controlPoolIds = getControlPoolIds(processContext);

        Opt16<Object> pageNum = RequestUtils.getProcessContextValue(processContext, ConstantsConfig.PAGENUM);
        if (!pageNum.isPresent()) {
            LogUtil.error("not found {} in request param", ConstantsConfig.PAGENUM);
            return null;
        }

        Map<String, Object> params = new HashMap<>();
        String appKey = contentControlJsfSourceConfig.getAppKey();
        String controlType = contentControlJsfSourceConfig.getControlType();
        String controlScene = contentControlJsfSourceConfig.getControlScenes();
        String deliveryMode = contentControlJsfSourceConfig.getDeliveryMode();
        String controlStrategy = contentControlJsfSourceConfig.getControlStrategy();
        Boolean sceneFromParams = contentControlJsfSourceConfig.getSceneFromParams();

        Opt16<Object> reqControlStrategy = RequestUtils.getProcessContextValue(processContext,
                ConstantsConfig.CONTROL_STRATEGY);
        if (reqControlStrategy.isPresent()) {
            controlStrategy = ConvertUtil.toStr(reqControlStrategy.orElse(null));
        }
        params.put(ConstantsConfig.TRACE_ID, processContext.getRequest().getRequestId());
        params.put(ConstantsConfig.APP_KEY, appKey);
        params.put(ConstantsConfig.CONTROL_POOL_IDS, controlPoolIds);
        params.put(ConstantsConfig.PIN, processContext.getRequest().getPin());
        params.put(ConstantsConfig.UUID_KEY, processContext.getRequest().getUuid());
        params.put(ConstantsConfig.PAGENUM, processContext.getRequest().getPageNum());
        params.put(ConstantsConfig.PAGESIZE, processContext.getRequest().getPageSize());
        params.put(ConstantsConfig.RECALL_FILTER_PARAM_KEY, Collections.emptyList());
        params.put(ConstantsConfig.DELIVERY_MODE, deliveryMode);
        params.put(ConstantsConfig.CONTROL_TYPE, controlType);
        params.put(ConstantsConfig.CONTROL_STRATEGY, controlStrategy);
        params.put(ConstantsConfig.CONTROL_SCENE, controlScene);

        if (sceneFromParams != null && sceneFromParams) {
            Opt16<Object> tempValue = RequestUtils.getProcessContextValue(processContext,
                    ConstantsConfig.RECALL_GA_SCENE_ID_KEY);
            if (tempValue.isPresent()) {
                List<String> gaSceneIds = ConvertUtil.toList(tempValue.get(), String.class);
                if (!gaSceneIds.isEmpty()) {
                    params.put(ConstantsConfig.CONTROL_SCENE, gaSceneIds.get(0));
                }
            }
        }
        return params;
    }

    private ApiResult<List<ResData>> sendRequest(Map<String, Object> params,
            ContentControlService contentControlService) {
        MertricHolder callerInfo = MertricProvider.registerInfo(RecallMonitorUtils.getEnvUmpKey(requestUmpKey),
                ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()),
                MetricTag.of("service", getDataSourceMonitorTag()));
        ApiResult<List<ResData>> apiResult = null;
        try {
            apiResult = contentControlService.queryData(params);
        }
        catch (Exception e) {
            MertricProvider.scopeFunctionError(callerInfo);
            LogUtil.warn("content control service queryData error", e);
        }
        if (apiResult == null || !ConstantsConfig.CCE_SUCCESS.equals(apiResult.getCode())) {
            MertricProvider.scopeFunctionError(callerInfo);
            LogUtil.warn("content control service queryData code error {}", apiResult);
        }
        MertricProvider.scopeEnd(callerInfo);
        return apiResult;
    }

    private List<BasicRecallItem> transRecallItems(List<ResData> resData) {
        if (CollectionUtils.isEmpty(resData)) {
            return Collections.emptyList();
        }
        List<BasicRecallItem> recallItemInners = new ArrayList<>(resData.size());
        resData.forEach(r -> {
            BasicRecallItem recallItem = new BasicRecallItem();
            recallItem.recallItemId(r.getContentId());
            recallItem.recallItemKey(r.getContentId());
            recallItem.matchScore(1d);
            recallItem.extData().put(brDimension.getName(), contentControlJsfSourceConfig.getDimension());
            Map<String, Object> dataMap = r.getDataMap();
            String contentInfo = ConvertUtil.toStr(dataMap.get("contentInfos"));
            if (StringUtils.isNotBlank(contentInfo)) {
                try {
                    Map<String, Object> contentMap = JSON.parseObject(contentInfo);
                    if (contentMap != null) {
                        for (Map.Entry<String, Object> entry : contentMap.entrySet()) {
                            String key = entry.getKey();
                            if (DYNAMIC_PARAMETER_MAP.containsKey(key)) {
                                String value = ConvertUtil.toStr(entry.getValue());
                                recallItem.extData().put(DYNAMIC_PARAMETER_MAP.get(key), value);
                                if (key.equals(ConstantsConfig.CONTROL_POOL_ID)) {
                                    recallItem.poolId(value);
                                }
                            }
                            else {
                                if ("score".equals(key)) {
                                    recallItem.matchScore(NumberUtils.parseDouble(entry.getValue()));
                                }
                                else {
                                    // recallItem.setFieldValue(key, entry.getValue());
                                    recallItem.extData().put(key, entry.getValue());
                                }
                            }
                        }
                    }
                }
                catch (Exception e) {
                    LogUtil.warn("parse contentInfo failed, contentInfo={}", contentInfo, e);
                }
            }
            recallItemInners.add(recallItem);
        });
        return recallItemInners;
    }

}
