package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.*;
import com.jd.gie.content.recall.basic.model.ESRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.enums.Type;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;

@Slf4j
@Data
public class SkuCmtESRecallProcessor extends CommonESRecallProcessor {

    private Serializable scoreCompiledExpr;

    protected String triggerParam;

    private Set<String> triggerKeys;

    @Override
    public int doProcess() {
        ProcessContext processContext = getProcessContext();
        List<TriggerItem> triggerItems = getTriggerItems(processContext);
        triggerKeys = extractTriggerKeys(triggerItems);

        AbstractESInvoker invoker = createESInvoker();
        invoker.setType(getRecallConfig().getType());
        ESInvokeParam invokeParam = buildInvokerParam(processContext);
        invokeParam.setTriggerItems(triggerItems);
        invoker.setInvokeParam(invokeParam);

        List<ESRecallItem> items = invokeTimedWait(processContext, invoker, getRecallConfig().getTimeout())
            .orElse(Collections.emptyList());
        if (TraceUtils.isTraceDebug()) {
            TraceUtils.addTraceLog("recall count:" + items.size());
        }
        ExposureUtils.ExposureFilterStats stats = new ExposureUtils.ExposureFilterStats();
        List<BasicRecallItem> recallItems = items.stream()
            .map(x -> transESItemToBasicRecallItem(processContext, x))
            .collect(Collectors.toList());
        recallItems = ExposureUtils.filter(processContext, recallItems, getRecallConfig().isRecallFilterByContent(),
                getRecallConfig().isRecallFilterByAuthor(), getRecallConfig().isRecallFilterBySku(),
                getRecallConfig().getRecallFilterExtFields(), getRecallConfig(), stats);
        LogUtil.info("exposure filter stats context={} content={} author={} sku={} ext={}",
                stats.getContentFilterContext(), stats.getContentFilterCount(), stats.getAuthorFilterCount(),
                stats.getSkuFilterCount(), stats.getExtFieldFilterCount());
        List<SimpleDoc> rowData = recallItems.stream()
            .map(x -> new SimpleDoc(brBasicRecallItem, x))
            .collect(Collectors.toList());
        MaterialItems emitItem = new MaterialItems(rowData);
        ScorerUtils.transItemMatchScore(scoreCompiledExpr, processContext, emitItem);

        return emitOutputData(emitItem, 0, MaterialItems.class, emitItem.getOutputCount());
    }

    protected AbstractESInvoker createESInvoker() {
        return new SkuCmtESInvoker(getRecallConfig().getDataSource());
    }

    @Override
    protected BasicRecallItem transESItemToBasicRecallItem(ProcessContext processContext, ESRecallItem esItem) {
        BasicRecallItem item = new BasicRecallItem();
        item.recallItemKey(esItem.itemKey());
        if (getRecallConfig().getType() == Type.article) {
            item.recallItemId(esItem.itemKey());
            item.recallItemKey(item.recallItemId());
        }
        else {
            throw new RuntimeException("not support content type" + getRecallConfig().getType());
        }

        item.extData().putAll(esItem.extData());
        item.extData().putAll(esItem.extMultiValueData());
        item.matchName(getRecallConfig().getMatchName());
        Object poolId = ProcessContextUtil.getValueFromProcessContext(processContext, "pool_id").orElse(null);
        if (poolId instanceof String) {
            item.poolId((String) poolId);
        }
        else if (poolId instanceof List) {
            item.poolId(((List<?>) poolId).get(0).toString());
        }
        item.matchScore(esItem.matchScore());
        item.type(getRecallConfig().getType().getValue());
        item.matchPriority(getRecallConfig().getMatchPriority());
        JimInvokeResultParseUtils.patchRecallConfigValue(item, getRecallConfig().getRowConfig());
        setKeyListFromTrigger(item);
        return item;
    }

}
