package com.jd.gie.content.recall.basic.operator.processor;

import cn.hutool.core.util.StrUtil;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Data
public class ParseExpoFromContextProcessor extends FlowProcessor {

    // 从请求串中解析曝光过滤数据，塞入到context中
    private Map<String, List<String>> multiDimFilterKeys;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        multiDimFilterKeys = (Map<String, List<String>>) processorConfig
            .getOrDefault(ConstantsConfig.MULTI_DIMENSION_FILTER_KEY, null);
        return multiDimFilterKeys;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        return true;
    }

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getAnonymousEmit(0).declareType(Object.class);
        return true;
    }

    @Override
    public int doProcess() {
        ProcessContext processContext = getAnonymousInput(ProcessContext.class, 0);
        if (multiDimFilterKeys == null || multiDimFilterKeys.isEmpty()) {
            return emitOutputData(Collections.emptyList(), 0, List.class, 0);
        }
        Map<String, Set<String>> multiFilterList = multiDimFilterKeys.entrySet()
            .stream()
            .collect(Collectors.toMap(Map.Entry::getKey, e -> {
                List<String> filterList = new ArrayList<>();
                for (String filterKey : e.getValue()) {
                    Object obj = processContext.getRequest().getExt(filterKey);
                    if (obj instanceof String) {
                        filterList.addAll(StrUtil.split((String) (obj), ",", true, true));
                    }
                    else if (obj instanceof List) {
                        filterList.addAll((List<String>) obj);
                    }
                    else {
                        LogUtil.error("not support value type:{}", obj.getClass().getSimpleName());
                    }
                }
                return new HashSet<>(filterList);
            }, (v1, v2) -> v1));

        if (log.isInfoEnabled()) {
            LogUtil.info("request param filter info:{}", multiFilterList);
        }
        processContext.addContextData(ConstantsConfig.MULTI_FILTER_CONTEXT_KEY, multiFilterList);
        return emitOutputData(multiFilterList, 0, Map.class, 1);
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.CONTEXT;
    }

}
