package com.jd.gie.content.recall.basic.operator.processor.rag;

import com.jd.gie.content.recall.basic.model.*;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.rag.VearchEmbRecallInvoker;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

@Slf4j
@Data
public class VearchEmbRecallProcessor extends AbstractEmbRecallProcessor {

    private EmbRecallConfig recallConfig = new VearchRecallConfig();

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig commonRecallConfig) {
        super.doInitProcessorConfig(processorConfig, commonRecallConfig);
        VearchRecallConfig recallConfig = (VearchRecallConfig) getRecallConfig();
        recallConfig.setDbName((String) processorConfig.get("dbName"));
        recallConfig.setSpaceName((String) processorConfig.get("spaceName"));
        return recallConfig;
    }

    @Override
    public int doInvokeProcess() {
        ProcessContext processContext = vertex.getAnonymousDependency(0).getTarget().getValue(ProcessContext.class);

        VearchEmbRecallInvoker invoker = new VearchEmbRecallInvoker(getRecallConfig().getDataSource(processContext),
                buildInvokerParam(processContext));
        invoker.setType(getRecallConfig().getType());
        invoker.setTimeout(getRecallConfig().getTimeout());
        invoker.setBizId(processContext.getBizId());
        MatchDocs<SimpleDoc> result = invoker.doInvoke().orElse(MatchDocs.EMPTY_DOCS);
        LogUtil.info("recall count:{}", result.getData().size());
        MaterialItems emitIem = new MaterialItems(result.getData());
        return emitOutputData(emitIem, 0, MaterialItems.class, emitIem.getOutputCount());
    }

}
