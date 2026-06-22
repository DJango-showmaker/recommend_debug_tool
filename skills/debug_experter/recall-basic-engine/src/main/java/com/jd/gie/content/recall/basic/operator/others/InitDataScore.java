package com.jd.gie.content.recall.basic.operator.others;

import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.domain.core.strategy.BaseStrategy;
import com.jd.ninen.graphengine.common.v2.ProcessorConfig;
import lombok.extern.log4j.Log4j2;

@Log4j2
public class InitDataScore extends BaseStrategy {

    protected void doInit(ProcessorConfig processorConfig) {
    }

    @Override
    public DataSet<Row> doStrategy(ProcessContext processContext, DataSet<Row> dataSet) {
        if (dataSet.isEmpty()) {
            return dataSet;
        }

        dataSet.forEach(row -> {
            row.setScore(0.0);
        });
        return dataSet;
    }

}
