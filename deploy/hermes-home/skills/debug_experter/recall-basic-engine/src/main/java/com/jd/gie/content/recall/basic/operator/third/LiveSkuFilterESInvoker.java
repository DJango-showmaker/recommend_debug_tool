package com.jd.gie.content.recall.basic.operator.third;

import com.jd.gie.content.recall.basic.model.ESDataSourceConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.TraceUtils;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.index.query.BoolQueryBuilder;

@Data
@Slf4j
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
public class LiveSkuFilterESInvoker extends LiveActivityESInvoker {

    public LiveSkuFilterESInvoker() {
    }

    public LiveSkuFilterESInvoker(String esSource) {
        super(esSource);
    }

    public LiveSkuFilterESInvoker(ESDataSourceConfig esConfig) {
        super(esConfig);
    }

    @Override
    protected void buildFilters(BoolQueryBuilder topQuery, ESInvokeParam invokeParam) {
        try {
            if (invokeParam.getBizFilterFunc() != null) {
                invokeParam.getBizFilterFunc().accept(topQuery, invokeParam);
            }
        }
        catch (Exception e) {
            LogUtil.error("Error building filter error{} {}", ContextUtils.getNodeId(), e.getMessage());
            if (TraceUtils.isTraceDebug()) {
                TraceUtils.addTraceLog("Error building filter error %s", e.getMessage());
            }
        }
    }

}
