package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.utils.BeansHolder;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.StringObjectMapTypeReference;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.MvelHelper;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import com.jd.rec.content.anyflow.framework.BizDUCCHolder;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.mvel2.MVEL;
import org.mvel2.ParserContext;

import java.io.Serializable;
import java.util.Map;
import java.util.function.Consumer;

@Slf4j
@Data
public class CommonConditionProcessor extends FlowProcessor {

    private static final ParserContext CTX;
    static {
        CTX = new ParserContext();
        MvelHelper.addImport(CTX);
    }

    private CommonRecallConfig recallConfig;

    @Override
    public int config(Object originOption, Consumer<Object> option) {
        String configKey = (String) originOption;
        BizDUCCHolder duccHolder = BeansHolder.getInstance().getDuccHolder();
        Map<String, Object> duccConfig = duccHolder.getConfig(configKey,
                (new StringObjectMapTypeReference()).getType());
        String condition;
        if (duccConfig == null) {
            condition = (String) originOption;
        }
        else {
            condition = (String) duccConfig.get("cond");
        }
        option.accept(condition);
        return 0;
    }

    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getAnonymousEmit(0).declareType(Boolean.class);
        return true;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);
        String condition = option();
        String condExprStr = ProcessContextUtil.getValueFromProcessContext(processContext, condition)
            .map(Object::toString)
            .orElse(condition);
        Map<String, Object> condContext = MvelHelper.createMvelContext(processContext);
        try {
            Serializable condExpr = MvelHelper.compile(condExprStr, CTX);
            Object result = MVEL.executeExpression(condExpr, condContext);
            if (result instanceof Boolean) {
                return emitOutputData((Boolean) result, 0, Boolean.class, 1);
            }
            else {
                LogUtil.error("not support condition value type, {} {}", result.getClass().getSimpleName(), result);
                return emitOutputData(false, 0, Boolean.class, 1);
            }
        }
        catch (Exception e) {
            LogUtil.error("eval condition error", e);
        }
        return emitOutputData(false, 0, Boolean.class, 1);
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.CONTEXT;
    }

}
