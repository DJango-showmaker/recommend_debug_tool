package com.jd.gie.content.recall.basic.operator.processor;

import com.jd.gie.content.recall.basic.operator.third.*;

public class TopicCommonEsRecallProcessor extends CommonESRecallProcessor {

    private static final String cacheHitUmpKey = "recall.basic.topic.boost.cache.hit";

    private static final String cacheRequestHitUmpKey = "recall.basic.topic.boost.cache.hit";

    private static final String cacheSizeUmpKey = "recall.basic.topic.boost.cache.size";

    protected AbstractESInvoker createESInvoker() {
        CommonTriggerESInvoker commonTriggerESInvoker = new CommonTriggerESInvoker(getRecallConfig().getDataSource());
        commonTriggerESInvoker.setCacheHitUmpKey(cacheHitUmpKey);
        commonTriggerESInvoker.setCacheRequestHitUmpKey(cacheRequestHitUmpKey);
        commonTriggerESInvoker.setCacheHitUmpKey(cacheSizeUmpKey);
        return commonTriggerESInvoker;
    }

}
