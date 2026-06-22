package com.jd.gie.content.recall.basic.operator.sort;

import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.infrastructure.domain.BaseSort;

import java.util.Comparator;

/**
 * @author hanxiaotao
 * @since 2024-12-17 星期二 22:07
 */
public class SimpleSort extends BaseSort {

    @Override
    public DataSet<Row> doSort(ProcessContext processContext, DataSet<Row> mainDataSet) {
        return mainDataSet.sort(Comparator.comparing(Row::getScore)).reverse();
    }

}
