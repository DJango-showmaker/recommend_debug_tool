package com.jd.gie.content.recall.basic.operator.others;

import com.jd.gie.core.model.base.AllFieldName;
import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.MapUtils;
import com.jd.gie.framework.domain.core.strategy.BaseStrategy;
import com.jd.ninen.graphengine.common.v2.ProcessorConfig;

import java.util.HashMap;
import java.util.Map;

/**
 * @author hanxiaotao
 * @since 2025-03-04 星期二 16:23
 */
public class RankTaskDataPrepare extends BaseStrategy {

    @Override
    protected void doInit(ProcessorConfig processorConfig) {

    }

    @Override
    public DataSet<Row> doStrategy(ProcessContext processContext, DataSet<Row> dataSet) {
        dataSet.forEach(r -> {
            Map<String, Double> modelScore = r.getFieldValue(AllFieldName.modelScore, new HashMap<>());
            if (MapUtils.isNotEmpty(modelScore)) {
                modelScore.forEach((k, v) -> {
                    if (v != null) {
                        r.setFieldValue(k, v);
                    }
                });
            }
        });
        return dataSet;
    }

}
