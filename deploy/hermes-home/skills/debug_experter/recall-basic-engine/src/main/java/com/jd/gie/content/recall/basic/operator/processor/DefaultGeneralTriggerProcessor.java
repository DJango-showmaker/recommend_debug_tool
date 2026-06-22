package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.lang.Pair;
import cn.hutool.core.util.NumberUtil;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.data.JimDBValuePatternFormat;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.DefaultGeneralTriggerInvoker;
import com.jd.gie.content.recall.basic.operator.third.CommonJimDBInvoker;
import com.jd.gie.content.recall.basic.operator.third.TriggerType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.JimUtils;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.RecallParamUtils;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.CommonMethods;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Slf4j
@Data
public class DefaultGeneralTriggerProcessor extends DefaultJimDBRecallProcessor {

    protected JimDBValuePatternFormat valuePatternFormat;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    public int config(Object originOption, Consumer<Object> option) {
        return super.config(originOption, option);
    }

    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        recallConfig.setTriggerCount(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TRIGGER_COUNT, "-1"))));
        recallConfig
            .setTriggerCountParamName(Opt16.ofNullable(processorConfig.get(ConstantsConfig.TRIGGER_COUNT_PARAM_NAME))
                .map(Object::toString)
                .orElse(null));
        recallConfig
            .setMultiTriggerCount((Map<String, Integer>) (processorConfig.get(ConstantsConfig.MULTI_TRIGGER_COUNT)));
        recallConfig.setTriggerSortStrategy(
                (String) processorConfig.getOrDefault(ConstantsConfig.TRIGGER_SORT_STRATEGY, "index"));
        recallConfig.setSortDirection((String) processorConfig.getOrDefault(ConstantsConfig.SORT_DIRECTION, null));
        recallConfig.setTriggerType(TriggerType.getValue(
                NumberUtil.parseInt(String.valueOf(processorConfig.getOrDefault(ConstantsConfig.TRIGGER_TYPE, "0")))));
        return recallConfig;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        boolean ret = super.afterInitProcessorConfig(config);
        valuePatternFormat = parseValuePattern(getRecallConfig().getValuePattern());
        return ret;
    }

    protected JimDBValuePatternFormat parseValuePattern(String pattern) {
        return JimUtils.parseValuePattern(pattern);
    }

    @Override
    protected Pair<String, List<CommonMethods.Parser>> initValuePattern(CommonRecallConfig recallConfig) {
        return null;
    }

    @Override
    public int doProcess() {
        ProcessContext anonymousInput = getAnonymousInput(ProcessContext.class, 0);
        if (anonymousInput == null) {
            LogUtil.error("get input null");
            return emitOutputData(null, 0, MaterialItems.class, 0);
        }
        return processWithContext(anonymousInput);
    }

    protected int processWithContext(ProcessContext processContext) {
        CommonJimDBInvoker invoker = getTriggerInvoker(processContext);
        return doProcessWithInvoker(invoker);
    }

    protected int processWithMaterialItems(MaterialItems items) {
        ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);
        CommonJimDBInvoker invoker = getTriggerInvoker(processContext);
        List<Row> rows = Opt16.ofNullable(items.data())
            .map(t -> t.stream().map(SimpleDoc::toRow).collect(Collectors.toList()))
            .orElse(Collections.emptyList());
        invoker.getBasicInvokeParam().rows(rows);
        return doProcessWithInvoker(invoker);
    }

    private int doProcessWithInvoker(CommonJimDBInvoker invoker) {
        MatchDocs<SimpleDoc> result = invoker.doInvoke().orElse(MatchDocs.EMPTY_DOCS);
        if (log.isInfoEnabled()) {
            LogUtil.info("recall count:{}", result.getData().size());
        }
        MaterialItems emitItem = new MaterialItems(result.getData());
        return emitOutputData(emitItem, 0, MaterialItems.class, emitItem.getOutputCount());
    }

    protected BasicRecallInvokeParam buildInvokerParam(ProcessContext processContext) {
        BasicRecallInvokeParam invokerParam = super.buildInvokerParam(processContext);
        invokerParam.triggerCount(RecallParamUtils.getParamTriggerCount(processContext, getRecallConfig()));
        invokerParam.triggerSortStrategy(getRecallConfig().getTriggerSortStrategy());
        invokerParam.triggerType(getRecallConfig().getTriggerType());
        invokerParam.valuePatternFormat(valuePatternFormat);
        return invokerParam;
    }

    protected CommonJimDBInvoker getTriggerInvoker(ProcessContext processContext) {
        CommonJimDBInvoker invoker = new DefaultGeneralTriggerInvoker(getRecallConfig().getDataSource(processContext),
                buildInvokerParam(processContext));
        invoker.setType(getRecallConfig().getType());
        invoker.setTimeout(getRecallConfig().getTimeout());
        if (getRecallConfig().getBatchSize() > 0) {
            invoker.setBatchSize(getRecallConfig().getBatchSize());
        }
        invoker.setBizId(processContext.getBizId());
        return invoker;
    }

}
