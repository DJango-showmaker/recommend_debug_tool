package com.jd.gie.content.recall.basic.operator.processor;

import com.alibaba.fastjson2.JSON;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.StringObjectMapTypeReference;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import lombok.Data;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.function.Consumer;

@Slf4j
@Data
public class CommonRenameProcessor extends FlowProcessor {

    private Map<String, String> renameConfig;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    public int config(Object originOption, Consumer<Object> option) {
        String configKey = (String) originOption;
        try {
            renameConfig = JSON.parseObject(configKey, (new StringObjectMapTypeReference()).getType());
        }
        catch (Exception ignored) {
        }
        option.accept(originOption);
        return 0;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        if (renameConfig == null) {
            renameConfig = (Map<String, String>) (Map<?, ?>) processorConfig;
        }
        return null;
    }

    protected boolean dataSetUp() {
        vertex.getNamedDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getNamedEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    public boolean afterInitProcessorConfig(Object config) {
        return super.afterInitProcessorConfig(config);
    }

    @Override
    public int doProcess() {
        MaterialItems items = getAnonymousInput(MaterialItems.class, 0);
        if (renameConfig != null && !renameConfig.isEmpty()) {
            Opt16.ofNullable(items.data()).peek(list -> list.forEach(x -> {
                renameConfig.forEach((key, value) -> {
                    if (x.getFieldValue(key) != null) {
                        x.setFieldValue(value, x.getFieldValue(key));
                        x.removeKey(key);
                    }
                });
            }));
        }

        return emitOutputData(items, 0, MaterialItems.class, items.getOutputCount());
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.NORMAL;
    }

}
