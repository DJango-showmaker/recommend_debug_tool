package com.jd.gie.content.recall.basic.operator.third;

import com.jd.gie.content.recall.basic.model.EmbRecallConfig;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.utils.*;
import com.jd.gie.framework.common.config.enums.Type;
import com.jd.gie.framework.common.mertrics.MertricProvider;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.pfinder.profiler.sdk.metric.MethodExecutionWatcher;
import com.jd.pfinder.profiler.sdk.metric.MetricTag;
import com.jd.rec.content.anyflow.framework.ContextUtils;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

@Slf4j
public abstract class AbstractSimpleDocRecallInvoker
        extends AbstractInvoker<Map<String, Object>, MatchDocs<SimpleDoc>, MatchDocs<SimpleDoc>> {

    protected static final String responseProcessUmpKey = "recall.basic.simpledoc.recall.response.process";

    protected static final String responseCountUmpKey = "recall.basic.simpledoc.recall.response.count";

    @Setter
    @Getter
    protected Type type;

    private String dataSource;

    @Getter
    protected BasicRecallInvokeParam basicInvokeParam;

    @Setter
    protected int timeout = 25;

    public AbstractSimpleDocRecallInvoker() {
    }

    public AbstractSimpleDocRecallInvoker(String dataSource, BasicRecallInvokeParam invokeParam) {
        this.dataSource = dataSource;
        this.basicInvokeParam = invokeParam;
    }

    @Override
    public Map<String, Object> requestParse() {
        return ((EmbRecallConfig) basicInvokeParam.recallConfig()).getRequestParams();
    }

    @Override
    public String getDataSource() {
        return dataSource;
    }

    @Override
    public Opt16<MatchDocs<SimpleDoc>> doInvoke() {
        return super.doInvoke();
    }

    @Override
    public Opt16<MatchDocs<SimpleDoc>> invoke(Map<String, Object> params) {
        return Opt16.ofNullable(getRecallResult(params));
    }

    protected abstract MatchDocs<SimpleDoc> getRecallResult(Map<String, Object> params);

    @Override
    public Opt16<MatchDocs<SimpleDoc>> responseParse(Opt16<MatchDocs<SimpleDoc>> values) {
        MonitorUtils.reportJimResponseCount(values, responseCountUmpKey);
        MethodExecutionWatcher watcher = MertricProvider.getWatcher(
                RecallMonitorUtils.getEnvUmpKey(responseProcessUmpKey), ContextUtils.getGraphId(),
                MetricTag.of("nodeId", ContextUtils.getNodeId()));
        try {
            return responseProcess(values);
        }
        catch (Exception e) {
            String requestId = ContextUtils.getRequestId();
            LogUtil.error("{} {} response process failed", requestId, ContextUtils.getNodeId(), e);
            MertricProvider.faultWatcher(watcher);
        }
        finally {
            MertricProvider.closeWatcher(watcher);
        }
        return Opt16.ofNullable(MatchDocs.EMPTY_DOCS);
    }

    protected abstract Opt16<MatchDocs<SimpleDoc>> responseProcess(Opt16<MatchDocs<SimpleDoc>> data);

}
