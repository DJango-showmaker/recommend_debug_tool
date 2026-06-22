package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.CommonJimDBInvoker;
import com.jd.gie.content.recall.basic.operator.third.TransTriggerDimensionJimDBInvoker;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.rec.anyflow.GraphDependency;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Data
public class Cid3ToSkuTransProcessor extends KKVScanProcessor {

    @Override
    protected boolean dataSetUp() {
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            GraphDependency dependency = vertex.getAnonymousDependency(i);
            dependency.getTarget().declareType(MaterialItems.class);
        }
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        super.afterInitProcessorConfig(config);
        return true;
    }

    @Override
    public int doProcess() {
        MaterialItems totalItem;
        if (vertex.getAnonymousDependencySize() > 0) {
            List<SimpleDoc> data = new ArrayList<>();
            for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
                MaterialItems temp = getAnonymousInput(MaterialItems.class, i);
                if (temp != null) {
                    data.addAll(temp.data());
                }
            }
            totalItem = new MaterialItems(data);
        }
        else {
            totalItem = vertex.getNamedDependency(0).getTarget().getValue(MaterialItems.class);
        }

        ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);

        BasicRecallInvokeParam invokerParam = buildInvokerParam(processContext);
        invokerParam.triggerItems(totalItem);
        CommonJimDBInvoker invoker = new TransTriggerDimensionJimDBInvoker(
                getRecallConfig().getDataSource(processContext), invokerParam);
        invoker.setType(getRecallConfig().getType());
        invoker.setTriggerType(getRecallConfig().getTriggerType());
        if (getRecallConfig().getTimeout() > 0) {
            invoker.setTimeout(getRecallConfig().getTimeout());
        }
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
    protected BasicRecallInvokeParam buildInvokerParam(ProcessContext processContext) {
        BasicRecallInvokeParam invokeParam = super.buildInvokerParam(processContext);
        invokeParam.triggerCountPerKey(getRecallConfig().getTriggerCountPerKey());
        invokeParam.recallSortStrategy(getRecallConfig().getRecallSortStrategy());
        invokeParam.matchCount(getRecallConfig().getMatchCount());
        invokeParam.matchPriority(getRecallConfig().getMatchPriority());
        invokeParam.matchName(getRecallConfig().getMatchName());
        invokeParam.triggerSourceMap(new HashMap<>());
        invokeParam.valuePatternFormat(getValuePatternFormat());
        return invokeParam;
    }

}
