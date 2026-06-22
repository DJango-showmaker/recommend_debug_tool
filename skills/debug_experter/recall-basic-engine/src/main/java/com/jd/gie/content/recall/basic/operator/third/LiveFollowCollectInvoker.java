package com.jd.gie.content.recall.basic.operator.third;

import com.jd.abtest.sdk.utils.IpUtils;
import com.jd.content.client.control.api.ContentControlService;
import com.jd.content.client.control.dto.ApiResult;
import com.jd.content.client.control.dto.ResData;
import com.jd.fastjson.JSON;
import com.jd.follow.collect.api.FollowCollectReadApi;
import com.jd.follow.collect.api.FollowCollectWriteApi;
import com.jd.follow.collect.dict.BizTypeEnum;
import com.jd.follow.collect.dict.RequestSourceEnum;
import com.jd.follow.collect.dict.SortConditionEnum;
import com.jd.follow.collect.request.ClientInfo;
import com.jd.follow.collect.request.PageRequest;
import com.jd.follow.collect.request.SceneInfo;
import com.jd.follow.collect.result.AggregateResult;
import com.jd.follow.collect.result.BaseResult;
import com.jd.follow.collect.result.FollowResult;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.data.ContentControlJsfSourceConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.mertrics.MertricHolder;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.ninen.entity.Item;
import com.jd.ninen.recall.entity.RecallItemInner;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import com.jd.ump.profiler.CallerInfo;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;

import java.util.*;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brDimension;

@Data
@Slf4j
public class LiveFollowCollectInvoker
        extends AbstractJsfInvoker<PageRequest, BaseResult<AggregateResult, FollowResult>, MaterialItems> {

    protected static final String followCollectResultEmptyUmp = "recall.basic.live.follow.collect.empty";

    private static final String CONTENT_RECALL_APPLICATION_NAME = "jdos_recall-engine-forcontent";

    private static final String BU_ID = "301";

    private static final String SITE_ID = "cn_retail_content_follow";

    private boolean needTop = false;

    public LiveFollowCollectInvoker() {
        super();
    }

    public LiveFollowCollectInvoker(String source) {
        super(source);
    }

    @Override
    public PageRequest requestParse() {
        return buildFollowCollectRequest();
    }

    @Override
    public Opt16<BaseResult<AggregateResult, FollowResult>> invoke(PageRequest request) {
        FollowCollectReadApi service = (FollowCollectReadApi) getService();
        return Opt16.ofNullable(sendRequest(request, service));
    }

    @Override
    public Opt16<MaterialItems> responseParse(Opt16<BaseResult<AggregateResult, FollowResult>> responseOpt) {
        if (!responseOpt.isPresent()) {
            LogUtil.warn("response is empty!");
        }
        List<TriggerItem> items = transRecallItems(responseOpt.map(BaseResult::getList).get());
        return Opt16.ofNullable(MaterialItems.fromTriggerItems(items));
    }

    private PageRequest buildFollowCollectRequest() {
        return PageRequest.builder()
            .clientInfo(ClientInfo.builder()
                .appName(CONTENT_RECALL_APPLICATION_NAME)
                .source(RequestSourceEnum.APP)
                .ip(IpUtils.getLocalIp())
                .build())
            .sceneInfo(SceneInfo.builder().buid(BU_ID).siteId(SITE_ID).build())
            .pin(processContext.getRequest().getPin())
            .pageNo(1)
            .pageSize(recallConfig.getTriggerCount() == null ? 100
                    : (recallConfig.getTriggerCount() < 0 ? 100 : recallConfig.getTriggerCount()))
            .page(true)
            .sortCondition(SortConditionEnum.DEFAULT_SORT.getName())
            .bizType(BizTypeEnum.CREATOR)
            .build();
    }

    private BaseResult<AggregateResult, FollowResult> sendRequest(PageRequest request, FollowCollectReadApi service) {
        MertricHolder callerInfo = MertricProvider.registerInfo(RecallMonitorUtils.getEnvUmpKey(requestUmpKey),
                ContextUtils.getGraphId(), MetricTag.of("nodeId", ContextUtils.getNodeId()),
                MetricTag.of("service", getDataSourceMonitorTag()));
        BaseResult<AggregateResult, FollowResult> result = null;
        try {
            result = service.getFollowListByPin(request);
        }
        catch (Exception e) {
            LogUtil.warn("live follow collect queryData error", e);
        }
        if (result == null || !result.isSuccess()) {
            MertricProvider.scopeFunctionError(callerInfo);
        }
        MertricProvider.scopeEnd(callerInfo);
        return result;
    }

    private List<TriggerItem> transRecallItems(List<FollowResult> data) {
        MertricHolder callerInfo = MertricProvider.registerInfo(
                RecallMonitorUtils.getEnvUmpKey(followCollectResultEmptyUmp), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        if (data == null || data.isEmpty()) {
            MertricProvider.scopeFunctionError(callerInfo);
            MertricProvider.scopeEnd(callerInfo);
            return Collections.emptyList();
        }

        return data.stream().filter(t -> needTop || !t.getTop()).map(r -> {
            TriggerItem item = new TriggerItem();
            item.triggerKey(r.getBizId());
            item.triggerName(ContextUtils.getNodeId());
            item.triggerScore(1d);
            item.setFieldValue("bizId", r.getBizId());
            item.triggerType(recallConfig.getTriggerType());
            return item;
        }).collect(Collectors.toList());
    }

}
