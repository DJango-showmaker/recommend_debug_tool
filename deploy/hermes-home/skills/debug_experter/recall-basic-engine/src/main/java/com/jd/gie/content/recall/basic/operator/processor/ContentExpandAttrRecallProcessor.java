package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.util.ObjectUtil;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.RecallType;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.ContentExpandAttrJimDBInvoker;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.ScorerUtils;
import com.jd.gie.core.model.consts.StringPool;
import com.jd.gie.core.model.util.StrUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.gie.framework.infrastructure.third.JimDbMGetInvoker;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;
import static com.jd.gie.content.recall.basic.operator.MaterialItems.EMPTY_MATERIAL_ITEMS;

@Slf4j
@Data
public class ContentExpandAttrRecallProcessor extends KKVScanProcessor {

    // 使用场景: 对Live扩展sku属性，liveId => [(liveId, skuId), (liveId, skuId)]

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(MaterialItems.class);
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    protected Map<String, BiFunction<JimDbMGetInvoker.InvokerParam, SimpleDoc, Object>> initReplaceKeys(
            CommonRecallConfig recallConfig) {
        String keyPattern = recallConfig.getKeyPattern();
        return StrUtils.extractBracesContent(keyPattern)
            .stream()
            .collect(Collectors.toMap(Function.identity(),
                    k -> (JimDbMGetInvoker.InvokerParam invokerParam, SimpleDoc r) -> {
                        if (r == null) {
                            LogUtil.info("recall item null");
                            return Opt16.of(StringPool.EMPTY);
                        }
                        else {
                            BasicRecallItem recallItem = r.getFieldValue(brBasicRecallItem);
                            if (recallItem != null) {
                                String poolIdKey = Opt16.ofNullable(((BasicRecallInvokeParam) invokerParam).poolIdKey())
                                    .orElse(ConstantsConfig.POOL_ID);
                                if (poolIdKey.equals(k)) {
                                    return getRecallItemPoolId(invokerParam, recallItem, poolIdKey);
                                }
                                else if (ConstantsConfig.CONTENT_ID.equals(k)) {
                                    return Opt16.ofNullable(recallItem.recallItemId());
                                }
                                else {
                                    LogUtil.error("not found key:{} in item", k);
                                    return "";
                                }
                            }
                            else {
                                LogUtil.warn("can not find recall item, {}", r.data());
                                return "";
                            }
                        }
                    }, (v1, v2) -> v2));
    }

    private String getRecallItemPoolId(JimDbMGetInvoker.InvokerParam invokerParam, BasicRecallItem recallItem,
            String poolIdKey) {
        String poolId = recallItem.poolId();
        if (poolId == null || poolId.isEmpty()) {
            Object value = ProcessContextUtil.getValueFromProcessContext(invokerParam.processContext(), poolIdKey)
                .orElse(null);
            if (value instanceof String) {
                poolId = (String) value;
            }
            else {
                if (value instanceof List) {
                    List<?> list = (List<?>) value;
                    if (list.size() > 1) {
                        throw new IllegalArgumentException("not support list length more than 1 ");
                    }
                    if (list.size() == 1) {
                        poolId = String.valueOf(list.get(0));
                    }
                }
                else {
                    throw new IllegalArgumentException("not support data type " + value.getClass().getSimpleName());
                }
            }
        }
        return poolId;
    }

    @Override
    public int doProcess() {
        MaterialItems depItems = getAnonymousInput(MaterialItems.class, 0);
        ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);

        BasicRecallInvokeParam invokerParam = buildInvokerParam(processContext);
        if (depItems != null) {
            invokerParam.recallItems(depItems);
            invokerParam.recallItemSourceMap(new HashMap<>(depItems.data().size()));
        }
        else {
            invokerParam.recallItems(EMPTY_MATERIAL_ITEMS);
            invokerParam.recallItemSourceMap(Collections.emptyMap());
        }
        ContentExpandAttrJimDBInvoker invoker = new ContentExpandAttrJimDBInvoker(
                getRecallConfig().getDataSource(processContext), invokerParam);
        invoker.setType(getRecallConfig().getType());

        if (getRecallConfig().getTimeout() > 0) {
            invoker.setTimeout(getRecallConfig().getTimeout());
        }
        if (getRecallConfig().getBatchSize() > 0) {
            invoker.setBatchSize(getRecallConfig().getBatchSize());
        }
        invoker.setBizId(processContext.getBizId());
        MatchDocs<SimpleDoc> result = invoker.doInvoke().orElse(MatchDocs.EMPTY_DOCS);
        LogUtil.info("recall count:{}", result.getData().size());

        MaterialItems items = new MaterialItems(result.getData());
        ScorerUtils.transItemMatchScore(getScoreCompiledExpr(), processContext, items);
        return emitOutputData(items, 0, MaterialItems.class, items.getOutputCount());
    }

    @Override
    protected BasicRecallInvokeParam buildInvokerParam(ProcessContext processContext) {
        BasicRecallInvokeParam invokeParam = super.buildInvokerParam(processContext);
        invokeParam.triggerCountPerKey(getRecallConfig().getTriggerCountPerKey());
        invokeParam.recallSortStrategy(getRecallConfig().getRecallSortStrategy());
        invokeParam.matchCount(getRecallConfig().getMatchCount());
        invokeParam.matchPriority(getRecallConfig().getMatchPriority());
        invokeParam.matchName(getRecallConfig().getMatchName());
        invokeParam.valuePatternFormat(getValuePatternFormat());
        invokeParam.rowConfig(getRecallConfig().getRowConfig());
        return invokeParam;
    }

    public RecallType getRecallType() {
        return RecallType.FETCH_ATTR;
    }

}
