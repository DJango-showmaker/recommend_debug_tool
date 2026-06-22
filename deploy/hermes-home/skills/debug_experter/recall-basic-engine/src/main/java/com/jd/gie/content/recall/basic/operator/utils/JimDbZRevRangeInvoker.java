package com.jd.gie.content.recall.basic.operator.utils;

import com.google.common.collect.Sets;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.third.AbstractJimDbInvoker;

import java.util.Map;
import java.util.Set;

public class JimDbZRevRangeInvoker extends AbstractJimDbInvoker<String, Set<String>, Set<String>> {

    private String keyPattern;

    private Map<String, String> params;

    public JimDbZRevRangeInvoker() {
    }

    public JimDbZRevRangeInvoker(String jimDbSource) {
        super(jimDbSource);
    }

    @Override
    public String requestParse() {
        return "";
    }

    @Override
    public Opt16<Set<String>> invoke(String s) {
        return Opt16.ofNullable(Sets.newHashSet());
    }

    public Set<String> zRevRange(String key, long begin, long end) {
        return this.getService().zRevRange(key, begin, end);
    }

    @Override
    public Opt16<Set<String>> responseParse(Opt16<Set<String>> r) {
        return null;
    }

}
