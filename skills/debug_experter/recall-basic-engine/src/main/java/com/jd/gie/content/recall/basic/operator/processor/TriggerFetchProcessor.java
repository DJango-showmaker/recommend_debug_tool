package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.CommonJimDBInvoker;
import com.jd.gie.content.recall.basic.operator.third.TriggerFetchInvoker;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Data
public class TriggerFetchProcessor extends DefaultGeneralTriggerProcessor {

    @Override
    public int doProcess() {
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);

        CommonJimDBInvoker invoker = getTriggerInvoker(processContext);
        invoker.setType(getRecallConfig().getType());
        invoker.setTimeout(getRecallConfig().getTimeout());
        if (getRecallConfig().getBatchSize() > 0) {
            invoker.setBatchSize(getRecallConfig().getBatchSize());
        }
        invoker.setBizId(processContext.getBizId());
        MatchDocs<SimpleDoc> result = invoker.doInvoke().orElse(MatchDocs.EMPTY_DOCS);
        LogUtil.info("recall count:{}", result.getData().size());
        MaterialItems emitItem = new MaterialItems(result.getData());
        return emitOutputData(emitItem, 0, MaterialItems.class, emitItem.getOutputCount());
    }

    @Override
    protected CommonJimDBInvoker getTriggerInvoker(ProcessContext processContext) {
        return new TriggerFetchInvoker(getRecallConfig().getDataSource(processContext),
                buildInvokerParam(processContext));
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.TRIGGER;
    }

}
