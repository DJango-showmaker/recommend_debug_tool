package com.jd.gie.content.recall.basic.operator.processor.rag;

import com.jd.gie.content.recall.basic.model.EmbRecallConfig;
import com.jd.gie.content.recall.basic.model.Ha3RecallConfig;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.rag.Ha3EmbRecallInvoker;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

@Slf4j
@Data
public class Ha3EmbRecallProcessor extends AbstractEmbRecallProcessor {

    private EmbRecallConfig recallConfig = new Ha3RecallConfig();

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig commonRecallConfig) {
        super.doInitProcessorConfig(processorConfig, commonRecallConfig);
        // EmbRecallConfig特有字段赋值
        Ha3RecallConfig ha3Config = (Ha3RecallConfig) this.recallConfig;
        ha3Config.setAssemblyQuery((String) processorConfig.getOrDefault("assemblyQuery", null));
        ha3Config.setKvPairs((Map<String, String>) processorConfig.getOrDefault("kvPairs", null));
        ha3Config.setHost((String) processorConfig.getOrDefault("host", null));
        return ha3Config;
    }

    @Override
    public int doInvokeProcess() {
        ProcessContext processContext = vertex.getAnonymousDependency(0).getTarget().getValue(ProcessContext.class);

        Ha3EmbRecallInvoker invoker = new Ha3EmbRecallInvoker(getRecallConfig().getDataSource(processContext),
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
