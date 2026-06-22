package com.jd.gie.content.recall.basic.api;

public interface IExposureFilter<T, C> {

    boolean skipFilter(C config);

}
