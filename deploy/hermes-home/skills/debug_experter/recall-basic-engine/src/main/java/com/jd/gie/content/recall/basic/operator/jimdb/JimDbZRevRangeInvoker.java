package com.jd.gie.content.recall.basic.operator.jimdb;

import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.third.AbstractJimDbInvoker;

import java.util.List;
import java.util.Set;

public class JimDbZRevRangeInvoker extends AbstractJimDbInvoker<String[], List<String>, DataSet<Row>> {

    public JimDbZRevRangeInvoker() {
    }

    public JimDbZRevRangeInvoker(String jimDbSource) {
        super(jimDbSource);
    }

    public Set<String> zRevRange(String key, long begin, long end) {
        return this.getService().zRevRange(key, begin, end);
    }

    @Override
    public String[] requestParse() {
        return new String[0];
    }

    @Override
    public Opt16<List<String>> invoke(String[] strings) {
        return null;
    }

    @Override
    public Opt16<DataSet<Row>> responseParse(Opt16<List<String>> r) {
        return null;
    }

}
