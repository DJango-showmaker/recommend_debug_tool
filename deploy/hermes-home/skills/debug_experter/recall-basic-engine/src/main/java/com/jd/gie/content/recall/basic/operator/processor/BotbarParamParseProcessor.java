package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ChaseKeyWordItem;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.Data;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Data
public class BotbarParamParseProcessor extends FlowProcessor {

    /**
     * 解析后的追词明细，供后续节点使用
     */
    public static final String CONTEXT_CHASE_KEY_WORD_ITEMS = "chaseKeyWordItems";

    /**
     * Jim key 占位符 {sku_id} 对应的 SKU 列表（与 TriggerFetch 等一致）
     */
    public static final String CONTEXT_SKU_ID_LIST = "sku_id";

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getAnonymousEmit(0).declareType(ProcessContext.class);
        return true;
    }

    @Override
    protected ProcessorType getProcessorType() {
        return ProcessorType.CONTEXT;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        return new Object();
    }

    @Override
    protected int doProcess() {
        ProcessContext processContext = vertex.getAnonymousDependency(0).getTarget().getValue(ProcessContext.class);
        Map<String, Object> extend = processContext.getRequest().getExtend();
        String chaseKeyWord = extend == null ? null : (String) extend.get("chaseKeyWord");

        if (extend == null) {
            LogUtil.info("botbar param parse skipped: extend is null");
        }
        else {
            LogUtil.debug("botbar param parse input: chaseKeyWordPresent={}, chaseKeyWordLength={}",
                    chaseKeyWord != null, chaseKeyWord == null ? 0 : chaseKeyWord.length());
        }

        List<ChaseKeyWordItem> items = ChaseKeyWordItem.parseList(chaseKeyWord);
        List<String> skuIds = ChaseKeyWordItem.skuIdList(items);

        processContext.addContextData(CONTEXT_CHASE_KEY_WORD_ITEMS, items);
        processContext.addContextData(CONTEXT_SKU_ID_LIST, skuIds.isEmpty() ? Collections.emptyList() : skuIds);

        LogUtil.info("botbar param parse result: chaseKeyWordItemCount={}, skuIdCount={}",
                items == null ? 0 : items.size(), skuIds == null ? 0 : skuIds.size());

        return emitOutputData(processContext, 0, ProcessContext.class, 1);
    }

}
