package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.gie.framework.common.config.context.ProcessContext;

import java.util.Optional;

public class ParamUtils {

    public static String getFromExtRecallParam(ProcessContext processContext, String param) {
        return Optional.ofNullable(processContext.getRequest().getExtRecallParam()).map(x -> x.get(param)).orElse(null);
    }

}
