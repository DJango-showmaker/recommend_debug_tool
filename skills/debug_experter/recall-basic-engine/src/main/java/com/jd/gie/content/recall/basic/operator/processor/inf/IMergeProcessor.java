package com.jd.gie.content.recall.basic.operator.processor.inf;

import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;

import java.util.List;
import java.util.Map;

public interface IMergeProcessor {

    default boolean logBeforeMergeResult(Map<String, Object> config) {
        if (config == null) {
            return false;
        }
        return "true".equals(config.getOrDefault(ConstantsConfig.NEED_LOG_BEFORE_MERGE_RECALL_TRACE, ""));
    }

    default boolean logAfterMergeResult(Map<String, Object> config) {
        if (config == null) {
            return false;
        }
        return "true".equals(config.getOrDefault(ConstantsConfig.NEED_LOG_AFTER_MERGE_RECALL_TRACE, ""));
    }

    void beforeMergeResult(List<MaterialItems> recallLists);

    void afterMergeResult(MaterialItems result);

    MaterialItems mergeResult(List<MaterialItems> materialItemsList);

}
