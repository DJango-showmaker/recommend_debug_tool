package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.content.client.control.dto.ApiResult;
import com.jd.content.client.control.dto.ResData;
import com.jd.fastjson.JSON;
import com.jd.gie.content.recall.basic.model.data.ContentControlJsfSourceConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.AbstractJsfInvoker;
import com.jd.gie.content.recall.basic.operator.third.GuaranteeContentRecallInvoker;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
public class GuaranteeContentRecallProcessor
        extends AbstractJsfRecallProcessor<Map<String, Object>, ApiResult<List<ResData>>> {

    private ContentControlJsfSourceConfig contentControlJsfSourceConfig;

    @Getter
    private final CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        contentControlJsfSourceConfig = JSON.parseObject(
                JSON.toJSONString(processorConfig.get("content_control_source_config")),
                ContentControlJsfSourceConfig.class);
        return processorConfig;
    }

    @Override
    protected AbstractJsfInvoker<Map<String, Object>, ApiResult<List<ResData>>, MaterialItems> getInvoker(
            ProcessContext processContext) {
        return new GuaranteeContentRecallInvoker(contentControlJsfSourceConfig);
    }

}
