package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjectUtil;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.data.JimDBValuePatternFormat;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.CommonKVJimDBInvoker;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.JimUtils;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RecallParamUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.CommonMethods;
import com.jd.gie.framework.common.util.Opt16;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;

@Slf4j
@Data
public class KVScanProcessor extends DefaultJimDBRecallProcessor {

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    private JimDBValuePatternFormat valuePatternFormat;

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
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
        return recallConfig;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        super.afterInitProcessorConfig(config);
        valuePatternFormat = parseValuePattern((CommonRecallConfig) config);
        return true;
    }

    protected JimDBValuePatternFormat parseValuePattern(CommonRecallConfig recallConfig) {
        String pattern = getValuePattern(recallConfig);
        return JimUtils.parseValuePattern(pattern);
    }

    @Override
    protected Pair<String, List<CommonMethods.Parser>> initValuePattern(CommonRecallConfig recallConfig) {
        return null;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);
        BasicRecallInvokeParam invokerParam = buildInvokerParam(processContext);
        CommonKVJimDBInvoker invoker = new CommonKVJimDBInvoker(recallConfig.getDataSource(processContext),
                invokerParam);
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

        MaterialItems emitIem = new MaterialItems(result.getData());
        return emitOutputData(emitIem, 0, MaterialItems.class, emitIem.getOutputCount());
    }

    @Override
    protected BasicRecallInvokeParam buildInvokerParam(ProcessContext processContext) {
        BasicRecallInvokeParam invokerParam = super.buildInvokerParam(processContext);
        invokerParam.recallSortStrategy(recallConfig.getRecallSortStrategy());
        invokerParam.matchCount(RecallParamUtils.getParamMatchCount(processContext, recallConfig));
        invokerParam.matchPriority(recallConfig.getMatchPriority());
        invokerParam.matchName(recallConfig.getMatchName());
        invokerParam.valuePatternFormat(valuePatternFormat);
        invokerParam.rowConfig(recallConfig.getRowConfig());
        return invokerParam;
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.RECALL;
    }

}
