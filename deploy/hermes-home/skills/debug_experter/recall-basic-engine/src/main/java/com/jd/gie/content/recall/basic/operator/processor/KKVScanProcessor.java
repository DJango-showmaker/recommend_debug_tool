package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.util.NumberUtil;
import com.alibaba.fastjson.JSON;
import com.github.benmanes.caffeine.cache.Cache;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.RecallType;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.CommonKKVJimDBInvoker;
import com.jd.gie.content.recall.basic.operator.third.CommonJimDBInvoker;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerPerKeyDetailConfig;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.core.model.consts.StringPool;
import com.jd.gie.core.model.util.StrUtils;
import com.jd.gie.framework.common.cache.CacheManager;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.MvelHelper;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.gie.framework.infrastructure.third.JimDbMGetInvoker;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brTriggerItem;

@Slf4j
@Data
public class KKVScanProcessor extends TriggerFetchProcessor {

    private Serializable scoreCompiledExpr;

    private CacheManager.CacheConfig cacheConfig;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    public KKVScanProcessor() {
        cacheConfig = new CacheManager.CacheConfig();
        cacheConfig.setCacheName("kkv_recall_expr_cache");
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        recallConfig.setTriggerCountPerKey(NumberUtil
            .parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TRIGGER_COUNT_PER_KEY, "-1"))));
        recallConfig.setTriggerCountPerKeyParamName(
                Opt16.ofNullable(processorConfig.get(ConstantsConfig.TRIGGER_COUNT_PER_KEY_PARAM_NAME))
                    .map(Object::toString)
                    .orElse(null));
        recallConfig.setTriggerCountPerKeySortStrategy(
                (String) processorConfig.getOrDefault(ConstantsConfig.TRIGGER_COUNT_PER_KEY_SORT_STRATEGY, null));
        Object detailConfigRaw = processorConfig.get(ConstantsConfig.TRIGGER_PER_KEY_DETAIL_CONFIG);
        if (detailConfigRaw != null) {
            recallConfig.setTriggerPerKeyDetailConfig(
                    JSON.parseObject(JSON.toJSONString(detailConfigRaw), TriggerPerKeyDetailConfig.class));
        }
        recallConfig
            .setRecallSortStrategy((String) processorConfig.getOrDefault(ConstantsConfig.RECALL_SORT_STRATEGY, null));
        recallConfig.setSortDirection((String) processorConfig.getOrDefault(ConstantsConfig.SORT_DIRECTION, null));
        recallConfig.setMatchCount(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.MATCH_COUNT, "-1"))));
        recallConfig
            .setMatchCountParamName(Opt16.ofNullable(processorConfig.get(ConstantsConfig.MATCH_COUNT_PARAM_NAME))
                .map(Object::toString)
                .orElse(null));
        recallConfig.setMatchPriority(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.MATCH_PRIORITY, "0"))));
        recallConfig.setMatchName(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.MATCH_NAME, "")));
        recallConfig.setTransScoreExpression(
                (String) processorConfig.getOrDefault(ConstantsConfig.TRANS_SCORE_EXPRESSION, null));
        recallConfig.setUseTriggerScore(
                "true".equals(processorConfig.getOrDefault(ConstantsConfig.KKV_SCORE_USE_TRIGGER_SCORE, null)));
        return recallConfig;
    }

    @Override
    protected boolean dataSetUp() {
        // 只支持一个data输入
        if (vertex.getAnonymousDependencySize() > 0) {
            for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
                vertex.getAnonymousDependency(i).getTarget().declareType(MaterialItems.class);
            }
        }
        else {
            vertex.getNamedDependency(0).getTarget().declareType(MaterialItems.class);
        }

        // 只支持一个data输出
        if (vertex.getAnonymousEmitSize() > 0) {
            vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        }
        else {
            vertex.getNamedEmit(0).declareType(MaterialItems.class);
        }
        return true;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        super.afterInitProcessorConfig(config);
        try {
            if (recallConfig.getTransScoreExpression() != null) {
                Cache<String, Serializable> cache = CacheManager.getInstance()
                    .getCache(recallConfig.getKeyPatternCacheConfig());
                if (null == cache) {
                    scoreCompiledExpr = MvelHelper.compile(recallConfig.getTransScoreExpression());
                }
                else {
                    scoreCompiledExpr = cache.get(recallConfig.getTransScoreExpression(), MvelHelper::compile);
                }
            }
        }
        catch (Exception e) {
            LogUtil.error("init score expr failed", e);
        }
        return true;
    }

    @Override
    protected Map<String, BiFunction<JimDbMGetInvoker.InvokerParam, SimpleDoc, Object>> initReplaceKeys(
            CommonRecallConfig recallConfig) {
        String keyPattern = getKeyPattern(recallConfig);
        return StrUtils.extractBracesContent(keyPattern)
            .stream()
            .collect(Collectors.toMap(Function.identity(),
                    k -> (JimDbMGetInvoker.InvokerParam invokerParam, SimpleDoc r) -> {
                        if (r == null) {
                            if (log.isInfoEnabled()) {
                                LogUtil.info("trigger item null");
                            }
                            if (TraceUtils.isTraceDebug()) {
                                TraceUtils
                                    .addTraceLog(String.format("%s %s trigger item null", ContextUtils.getNodeId(), k));
                            }
                            return Opt16.of(StringPool.EMPTY);
                        }
                        else {
                            if (VERSION_TARGET_INDEX_NAME_KEY.equals(k)) {
                                return Opt16.ofNullable(invokerParam.source().get(k)).orElse(StringPool.EMPTY);
                            }
                            TriggerItem triggerItem = r.getFieldValue(brTriggerItem);
                            String poolIdKey = Opt16.ofNullable(((BasicRecallInvokeParam) invokerParam).poolIdKey())
                                .orElse(ConstantsConfig.POOL_ID);
                            if (triggerItem != null) {
                                if (poolIdKey.equals(k)) {
                                    return getTriggerPoolId(invokerParam, triggerItem, poolIdKey);
                                }
                                else if (ConstantsConfig.TRIGGER_ID.equals(k)) {
                                    return Opt16.ofNullable(triggerItem.triggerKey());
                                }
                                else if (triggerItem.generalKeys() != null
                                        && triggerItem.generalKeys().getFieldValue(k) != null) {
                                    return Opt16.ofNullable(triggerItem.generalKeys().getFieldValue(k));
                                }
                                else {
                                    Opt16<Object> optVal = RequestUtils
                                        .getProcessContextValue(invokerParam.processContext(), k);
                                    if (optVal.isPresent()) {
                                        return optVal;
                                    }
                                    else {
                                        LogUtil.info("can not find key:{} in item", k);
                                        if (TraceUtils.isTraceDebug()) {
                                            TraceUtils.addTraceLog(String.format("%s can not find key:%s in item",
                                                    ContextUtils.getNodeId(), k));
                                        }
                                        return "";
                                    }
                                }
                            }
                            else if (r.getFieldValue(k) != null) {
                                return Opt16.ofNullable(r.getFieldValue(k));
                            }
                            else if (poolIdKey.equals(k)) {
                                return getTriggerPoolId(invokerParam, null, poolIdKey);
                            }
                            else {
                                LogUtil.warn("can not find trigger item, {}", r.data());
                                return "";
                            }
                        }
                    }, (v1, v2) -> v2));
    }

    protected Object getTriggerPoolId(JimDbMGetInvoker.InvokerParam invokerParam, TriggerItem triggerItem,
            String poolIdKey) {
        Object poolId = null;
        if (triggerItem != null) {
            poolId = triggerItem.poolId();
        }
        if (poolId == null) {
            poolId = ProcessContextUtil.getValueFromProcessContext(invokerParam.processContext(), poolIdKey)
                .orElse(null);
        }
        return poolId;
    }

    @Override
    public int doProcess() {
        MaterialItems depItems = getInputData();
        ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);

        BasicRecallInvokeParam invokeParam = buildInvokerParam(processContext);
        invokeParam.triggerItems(depItems);
        CommonJimDBInvoker invoker = new CommonKKVJimDBInvoker(recallConfig.getDataSource(processContext), invokeParam);
        invoker.setType(recallConfig.getType());

        if (recallConfig.getTimeout() > 0) {
            invoker.setTimeout(recallConfig.getTimeout());
        }
        if (recallConfig.getBatchSize() > 0) {
            invoker.setBatchSize(recallConfig.getBatchSize());
        }
        invoker.setBizId(processContext.getBizId());
        MatchDocs<SimpleDoc> result = invoker.doInvoke().orElse(MatchDocs.EMPTY_DOCS);
        LogUtil.info("recall count:{}", result.getData().size());
        MaterialItems items = new MaterialItems(result.getData());
        ScorerUtils.transItemMatchScore(scoreCompiledExpr, processContext, items);
        return emitOutputData(items, 0, MaterialItems.class, items.getOutputCount());
    }

    @Override
    protected BasicRecallInvokeParam buildInvokerParam(ProcessContext processContext) {
        BasicRecallInvokeParam invokeParam = super.buildInvokerParam(processContext);
        invokeParam.triggerCountPerKey(RecallParamUtils.getParamTriggerCountPerKey(processContext, recallConfig));
        invokeParam.triggerCountPerKeySortStrategy(recallConfig.getTriggerCountPerKeySortStrategy());
        invokeParam.triggerPerKeyDetailConfig(recallConfig.getTriggerPerKeyDetailConfig());
        invokeParam.recallSortStrategy(recallConfig.getRecallSortStrategy());
        invokeParam.matchCount(RecallParamUtils.getParamMatchCount(processContext, recallConfig));
        invokeParam.matchPriority(recallConfig.getMatchPriority());
        invokeParam.matchName(recallConfig.getMatchName());
        invokeParam.triggerSourceMap(new HashMap<>());
        invokeParam.rowConfig(recallConfig.getRowConfig());
        invokeParam.poolIdKey(recallConfig.getPoolIdKey());
        return invokeParam;
    }

    protected MaterialItems getInputData() {
        MaterialItems depItems;
        if (vertex.getAnonymousDependencySize() > 0) {
            List<SimpleDoc> data = new ArrayList<>();
            for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
                MaterialItems temp = getAnonymousInput(MaterialItems.class, i);
                if (temp != null && temp.data() != null) {
                    data.addAll(temp.data());
                }
            }
            depItems = new MaterialItems(data);
        }
        else {
            depItems = getNamedIndexInput(MaterialItems.class, 0);
        }
        return depItems;
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.RECALL;
    }

    protected RecallType getRecallType() {
        return RecallType.KKV;
    }

}
