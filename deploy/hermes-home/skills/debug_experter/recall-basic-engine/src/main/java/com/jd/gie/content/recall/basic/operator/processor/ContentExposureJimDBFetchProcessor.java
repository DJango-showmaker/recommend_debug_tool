package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.ExpoItem;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.CommonJimDBInvoker;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.PVLogInfoUtils;
import com.jd.gie.core.model.util.NumberUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.*;

@Slf4j
@Data
public class ContentExposureJimDBFetchProcessor extends DefaultJimDBRecallProcessor {

    // 从jimdb读取曝光过滤的数据
    private long contentFilterTS;

    private long authorFilterTS;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        int contentFilterGap = NumberUtils.parseNumber(
                String.valueOf(processorConfig.getOrDefault("content_filter_latest_gap", "-1")), Integer.class);
        contentFilterTS = -1;
        if (contentFilterGap > 0) {
            contentFilterTS = System.currentTimeMillis() - contentFilterGap;
        }

        int authorFilterGap = NumberUtils
            .parseNumber(String.valueOf(processorConfig.getOrDefault("author_filter_latest_gap", "-1")), Integer.class);
        authorFilterTS = -1;
        if (contentFilterGap > 0) {
            authorFilterTS = System.currentTimeMillis() - authorFilterGap;
        }
        return recallConfig;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        return super.afterInitProcessorConfig(config);
    }

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getAnonymousEmit(0).declareType(ProcessContext.class);
        return true;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);

        CommonJimDBInvoker invoker = new CommonJimDBInvoker(recallConfig.getDataSource(processContext),
                buildInvokerParam(processContext));
        invoker.setType(recallConfig.getType());
        invoker.setTimeout(recallConfig.getTimeout());
        invoker.setLogSearchKey(getProcessorType());
        if (recallConfig.getBatchSize() > 0) {
            invoker.setBatchSize(recallConfig.getBatchSize());
        }
        invoker.setBizId(processContext.getBizId());
        MatchDocs<SimpleDoc> result = invoker.doInvoke().orElse(MatchDocs.EMPTY_DOCS);
        LogUtil.info("recall count:{}", result.getData().size());

        List<ExpoItem> expoList = result.getData().stream().map(x -> {
            String itemId = x.getFieldValue(brItemId);
            long ts = x.getFieldValue(brExpoTimeStamp);
            String authorId = x.getFieldValue(brAuthorId);
            return new ExpoItem(itemId, ts, authorId);
        }).collect(Collectors.toList());

        Set<String> contentExpoSet;
        if (contentFilterTS > 0) {
            contentExpoSet = expoList.stream()
                .filter(x -> x.getTimeStamp() > contentFilterTS)
                .map(ExpoItem::getItemKey)
                .collect(Collectors.toSet());
        }
        else {
            contentExpoSet = expoList.stream().map(ExpoItem::getItemKey).collect(Collectors.toSet());
        }

        Set<String> authorExpoSet;
        if (authorFilterTS > 0) {
            authorExpoSet = expoList.stream()
                .filter(x -> x.getTimeStamp() > contentFilterTS)
                .map(ExpoItem::getAuthorId)
                .collect(Collectors.toSet());
        }
        else {
            authorExpoSet = expoList.stream().map(ExpoItem::getAuthorId).collect(Collectors.toSet());
        }
        processContext.addContextData(ConstantsConfig.EXPO_CONTENT_FILTER_LIST, contentExpoSet);
        LogUtil.info("content_expo:{}", contentExpoSet);
        PVLogInfoUtils.log("content_expo", contentExpoSet);
        processContext.addContextData(ConstantsConfig.EXPO_AUTHOR_FILTER_LIST, authorExpoSet);
        LogUtil.info("author_expo:{}", authorExpoSet);
        PVLogInfoUtils.log("author_expo", authorExpoSet);
        return emitOutputData(processContext, 0, ProcessContext.class, 1);
    }

    @Override
    protected BasicRecallInvokeParam buildInvokerParam(ProcessContext processContext) {
        return super.buildInvokerParam(processContext);
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.CONTEXT;
    }

}
