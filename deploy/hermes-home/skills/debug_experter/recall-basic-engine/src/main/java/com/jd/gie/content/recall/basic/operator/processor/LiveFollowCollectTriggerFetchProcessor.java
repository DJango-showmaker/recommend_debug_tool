package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.follow.collect.request.PageRequest;
import com.jd.follow.collect.result.AggregateResult;
import com.jd.follow.collect.result.BaseResult;
import com.jd.follow.collect.result.FollowResult;
import com.jd.gie.content.recall.basic.model.data.ContentControlJsfSourceConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.AbstractJsfInvoker;
import com.jd.gie.content.recall.basic.operator.third.LiveFollowCollectInvoker;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.Getter;

import java.util.Map;

@Getter
public class LiveFollowCollectTriggerFetchProcessor
        extends AbstractJsfRecallProcessor<PageRequest, BaseResult<AggregateResult, FollowResult>> {

    private boolean needTopAuthor;

    @Getter
    private final CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        needTopAuthor = (Boolean) processorConfig.getOrDefault("needTopAuthor", true);
        return processorConfig;
    }

    @Override
    protected AbstractJsfInvoker<PageRequest, BaseResult<AggregateResult, FollowResult>, MaterialItems> getInvoker(
            ProcessContext processContext) {
        LiveFollowCollectInvoker invoker = new LiveFollowCollectInvoker(recallConfig.getDataSource(processContext));
        invoker.setProcessContext(processContext);
        invoker.setRecallConfig(recallConfig);
        invoker.setNeedTop(needTopAuthor);
        return invoker;
    }

}
