package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Opt;
import cn.hutool.core.map.MapBuilder;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.text.CharSequenceUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.TypeReference;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.core.model.consts.StringPool;
import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.core.model.util.StrUtils;
import com.jd.gie.framework.common.config.consts.ConstantsFrame;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.gie.framework.infrastructure.third.SearcherInvoker;
import com.jd.ninen.util.ConvertUtil;
import lombok.Getter;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import lombok.extern.log4j.Log4j2;
import org.apache.commons.compress.utils.Lists;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.stream.Collectors;

import static com.jd.gie.framework.common.config.consts.ConstantsFrame.*;
import static com.jd.gie.framework.common.util.BusinessStringPool.*;

/**
 * Created On 2024-06-20
 *
 * @author ph
 * @package com.jd.ninen.rec.operators.core.recall
 * @date 2024/6/20 21:02
 * @since 1.0.0
 */
@Log4j2
@Getter
public class SearcherJsfRecallProcessor extends FlowProcessor {

    protected List<String> matchKey;

    protected String recallId;

    protected String jsfSource;

    protected Integer deliverMode;

    protected String errorText;

    protected Integer recallCount;

    protected String recallScale;

    protected JSONObject bizParam;

    protected List<String> extParams;

    protected Map<String, String> materialType;

    protected String sceneType = "scene";

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getNamedEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    protected ProcessorType getProcessorType() {
        return ProcessorType.RECALL;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        // 从请求参数里来?
        matchKey = ObjectUtil.defaultIfNull((List<String>) processorConfig.get(P_C_MATCH_KEY), Collections.emptyList());
        recallId = (String) processorConfig.get("recallId");
        jsfSource = (String) processorConfig.get(JSF_SOURCE);
        deliverMode = (Integer) processorConfig.get("deliverMode");
        materialType = JSON.parseObject((String) processorConfig.get("materialType"), Map.class);

        // 常规初始化
        recallCount = (Integer) processorConfig.get("recallCount");
        recallScale = (String) processorConfig.get("recallScale");
        bizParam = (JSONObject) processorConfig.get("bizParam");
        extParams = (List<String>) processorConfig.get("extParams");
        sceneType = (String) processorConfig.get("sceneType");
        return processorConfig;
    }

    @Override
    protected int doProcess() {
        try {
            ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);
            SearcherInvoker invoker = new SearcherInvoker(jsfSource, recallId);

            invoker.setBizId(processContext.getBizId());
            invoker.postInvoke = responseBaseOpt -> {
                responseBaseOpt
                    .ifPresent(responseBase -> processContext.addContextData("responseCode", responseBase.getCode()));
                return true;
            };
            Map<String, String> map = Optional.ofNullable(bizParam)
                .map(bp -> bp.getJSONObject(processContext.getBizId()))
                .map(v -> v.to(new TypeReference<Map<String, String>>() {
                }))
                .orElse(Collections.emptyMap());
            Map<String, Object> matchMap = processMatchKey(processContext, this.matchKey);
            Integer recallNum = Opt16.ofNullable(recallScale)
                .flatMap(scale -> Opt16.ofNullable(processContext.getContextData())
                    .flatMap(o -> Opt16.ofNullable(matchMap)
                        .map(m -> m.get(RECALL_TOTAL_NUM))
                        .map(String::valueOf)
                        .map(total -> NumberUtil.mul(total, scale))
                        .map(r -> (int) r.doubleValue())))
                .orElse(recallCount);
            LogUtil.info("RecallId: {}, recallNum: {}", recallId, recallNum);
            DataSet<Row> ret = Opt
                .ofTry(() -> invoker.setDeliverMode(deliverMode)
                    .setParams(getParams(sceneType, processContext, matchMap, recallNum, map, extParams))
                    .setPtypeMappingMType(materialType)
                    .setBizId(processContext.getBizId())
                    .doInvoke()
                    .orElseGet(DataSet::new))
                .ifFail(e -> {
                    throw new RuntimeException("searcherJsfRecall error: ", e);
                })
                .orElseGet(DataSet::new);

            MaterialItems items = new MaterialItems(
                    ret.getData().stream().map(SimpleDoc::convertFromRow).collect(Collectors.toList()));
            return emitOutputData(items, 0, MaterialItems.class, items.getOutputCount());
        }
        catch (Exception e) {
            LogUtil.error("SearcherJsfRecallProcessor error", e);
        }
        return -1;
    }

    protected static Map<String, Object> getParams(String sceneType, ProcessContext processorContext,
            Map<String, Object> matchMap, Integer recallCount, Map<String, String> bizParam, List<String> extParams) {
        List<String> areaIds = Lists.newArrayList();
        if (processorContext.getRequest().getExtend() != null) {
            areaIds = Opt.ofNullable(processorContext.getRequest().getExtend().get("area"))
                .map(v -> CharSequenceUtil.split(ConvertUtil.toStr(v), StringPool.C_UNDERSCORE))
                .orElse(Collections.emptyList());
        }
        MapBuilder<String, Object> paramsBuilder = MapUtil.<String, Object>builder()
            .put(recallCount != null, "recallCount", recallCount)
            .put(CollUtil.isNotEmpty(areaIds), "areaIds", areaIds)
            .put("biz_id", processorContext.getBizId())
            .put("ckLogSwitch",
                    JsonUtils
                        .getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(), "ckLogSwitch",
                                Boolean.class)
                        .get())
            .put(StringUtils.isNotEmpty(processorContext.getRequest().getChannel()), "channel",
                    processorContext.getRequest().getChannel())
            .put(null != processorContext.getRequest().getExt("type"), "type",
                    (Integer) processorContext.getRequest().getExt("type"))
            .put(FORCE_BOT, processorContext.getRequest().getForceBot().getValue())
            .put(StringUtils.isNotBlank(processorContext.getRequest().getSkuList()), "skuList",
                    processorContext.getRequest().getSkuList())
            .put(processorContext.getRequest().getSpuId() != null, "spuId",
                    ConvertUtil.toStr(processorContext.getRequest().getSpuId()))
            .put("preRankCount", -1);
        processRecallExtParam(paramsBuilder, processorContext, extParams);
        Opt.ofNullable(matchMap)
            .filter(MapUtil::isNotEmpty)
            .orElse(NULL_2_JSON_OBJECT)
            .forEach((k, v) -> paramsBuilder.put(StrUtil.isNotEmpty(StrUtils.trimToNull(v)), k, v));

        if (processorContext.getRequest().getExtend() != null
                && processorContext.getRequest().getExtend().get("poolIds") != null) {
            paramsBuilder.put("pool_id", processorContext.getRequest().getExtend().get("poolIds"));
        }
        if (processorContext.getRequest().getExtend() != null
                && processorContext.getRequest().getExtend().get("ga_pool_id") != null) {
            paramsBuilder.put("ga_pool_id", processorContext.getRequest().getExtend().get("ga_pool_id"));
        }
        // 大接口poolIds填充
        if (processorContext.getRecommendParam().get("poolIds") != null) {
            paramsBuilder.put("pool_id", processorContext.getRecommendParam().get("poolIds"));
        }

        if (processorContext.getRequest().getMixPoolId() != null) {
            paramsBuilder.putAll(processorContext.getRequest()
                .getMixPoolId()
                .entrySet()
                .stream()
                .filter(entry -> StringUtils.isNotBlank(entry.getValue()))
                .collect(Collectors.toMap(Map.Entry::getKey,
                        entry -> Arrays.asList(entry.getValue().split(StringPool.COMMA)))));
        }

        if (processorContext.getRequest().getExtRecallParam() != null) {
            if (StringUtils.isNotEmpty(sceneType) && sceneType.equals("live")) {
                paramsBuilder.putAll(processorContext.getRequest()
                    .getExtRecallParam()
                    .entrySet()
                    .stream()
                    .collect(Collectors.toMap(entry -> entry.getKey(),
                            entry -> Arrays.asList(entry.getValue().split(",")))));
            }
            else {
                paramsBuilder.putAll(processorContext.getRequest()
                    .getExtRecallParam()
                    .entrySet()
                    .stream()
                    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));

            }
        }

        paramsBuilder.put("client",
                Optional.ofNullable(processorContext.getRequest().getExtend()).map(e -> e.get("client")).orElse(""));
        paramsBuilder.put("clientVersion",
                Optional.ofNullable(processorContext.getRequest().getExtend())
                    .map(e -> e.get("clientVersion"))
                    .orElse(""));
        paramsBuilder.put("commonFilter", processorContext.getRequest().getExt().get(ConstantsFrame.COMMON_FILTER));

        Map<String, Object> params = paramsBuilder.build();
        if (MapUtil.isNotEmpty(bizParam)) {
            params.putAll(bizParam);
        }
        params.putAll(processorContext.getRequest().getExt());
        ProcessContextUtil.getValueFromProcessContext(processorContext, VECTOR_INFO).ifPresent(v -> {
            params.put("queries", v);
        });
        return new JSONObject(MapUtil.<String, Object>builder()
            .put(REQUEST_ID, processorContext.getRequest().getRequestId())
            .put("pin",
                    ProcessContext.PreStateEnum.RECOMMEND_OFF == processorContext.getRequest().getPreState() ? null
                            : processorContext.getRequest().getPin())
            .put("refId", processorContext.getRequest().getRefId())
            .put("uuid", processorContext.getRequest().getUuid())
            .put("isDebug", processorContext.getRequest().isDebug())
            .put("pageNum", processorContext.getRequest().getPageNum())
            .put("params", new JSONObject(params))
            .put("subPoolId", processorContext.getRecommendParam().get("subPoolId"))
            .map());
    }

    private static void processRecallExtParam(MapBuilder<String, Object> paramsBuilder, ProcessContext processorContext,
            List<String> extParams) {
        CollUtil.emptyIfNull(extParams)
            .forEach(param -> Opt16.ofNullable(processorContext.getValueContextData(param))
                .or(() -> Opt16.ofNullable(MapUtil.emptyIfNull(processorContext.getRequest().getExtend()).get(param))
                    .or(() -> Opt16.ofNullable(processorContext.getRequest().getExt(param))))
                .ifPresent(o -> paramsBuilder.put(param, o)));
    }

    @NotNull
    public static Map<String, Object> processMatchKey(ProcessContext processorContext, List<String> matchKeys) {
        return CollUtil.emptyIfNull(matchKeys)
            .stream()
            .map(mk -> processorContext.getValueContextData(mk))
            .filter(Objects::nonNull)
            .flatMap(o -> ((Map<String, Object>) o).entrySet().stream())
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a));
    }

}
