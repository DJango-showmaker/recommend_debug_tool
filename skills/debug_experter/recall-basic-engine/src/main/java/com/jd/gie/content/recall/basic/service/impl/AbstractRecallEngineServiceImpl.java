package com.jd.gie.content.recall.basic.service.impl;

import com.jd.gie.framework.manager.solution.FrameworkSolutionImpl;
import com.jd.ninen.recall.IRecallEngineService;
import com.jd.ninen.recall.entity.RecallItem;
import com.jd.ninen.recall.entity.ResponseBase;
import com.jd.ninen.recall.entity.ResponseBaseFury;
import com.jd.ninen.recall.entity.SearcherInfo;

import java.util.List;
import java.util.Map;

public abstract class AbstractRecallEngineServiceImpl extends FrameworkSolutionImpl implements IRecallEngineService {

    @Override
    public ResponseBase exeGraph(String bizId, Map<String, Object> userRequest) {
        throw new RuntimeException("not implement");
    }

    @Override
    public ResponseBase<List<RecallItem>> query(String bizid, Map<String, Object> userRequest) {
        throw new RuntimeException("not implement");
    }

    @Override
    public ResponseBase<SearcherInfo> searcherRecall(String bizId, Map<String, Object> userRequest) {
        throw new RuntimeException("not implement");
    }

    @Override
    public ResponseBaseFury searcherRecallWithFury(String bizId, Map<String, Object> userRequest) {
        throw new RuntimeException("not implement");
    }

    @Override
    public int getPartStatus(String index, long partId) {
        throw new RuntimeException("not implement");
    }

    @Override
    public String getSnapshot(int level, String requestId) {
        throw new RuntimeException("not implement");
    }

    @Override
    public String dslQuery(String contextName, String collectionName, Map<String, Object> dsl, List<Long> partIds) {
        throw new RuntimeException("not implement");
    }

}
