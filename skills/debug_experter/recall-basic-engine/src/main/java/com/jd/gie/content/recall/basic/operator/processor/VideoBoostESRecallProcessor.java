package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.AbstractESInvoker;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.VideoBoostESInvoker;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.common.util.ProcessContextUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

/**
 * VideoBoost ES召回处理器
 */
@Slf4j
public class VideoBoostESRecallProcessor extends CommonESRecallProcessor {

    private static final String TRIGGER_COUNT_CONFIG_KEY = "all_tag_num";

    /**
     * 创建VideoBoostESInvoker
     * @return VideoBoostESInvoker实例
     */
    @Override
    protected AbstractESInvoker createESInvoker() {
        return new VideoBoostESInvoker(getRecallConfig().getDataSource());
    }

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(ProcessContext.class);
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    protected ProcessContext getProcessContext() {
        ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);
        Opt16<Object> tagCount = ProcessContextUtil.getValueFromProcessContext(processContext,
                TRIGGER_COUNT_CONFIG_KEY);
        if (tagCount.isPresent()) {
            getRecallConfig().setTriggerCount(Integer.valueOf(String.valueOf(tagCount.get())));
        }
        return processContext;
    }

    @Override
    protected BasicRecallItem transESItemToBasicRecallItem(ProcessContext processContext, ESRecallItem esItem) {
        BasicRecallItem item = super.transESItemToBasicRecallItem(processContext, esItem);
        if (item == null) {
            return null;
        }

        String poolId = (String) item.extData().get("pool_id");
        if (StringUtils.isNotBlank(poolId) && poolId.contains(",")) {
            poolId = poolId.substring(0, poolId.indexOf(","));
        }
        item.poolId(poolId);
        return item;
    }

}