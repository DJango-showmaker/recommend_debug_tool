package com.jd.gie.content.recall.basic.operator.third;

import com.google.common.base.Joiner;
import com.jd.gie.content.recall.basic.operator.third.es.BasicRecallDataSourceFactory;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.model.ESDataSourceConfig;
import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.action.get.GetResponse;
import org.elasticsearch.action.get.MultiGetItemResponse;
import org.elasticsearch.action.get.MultiGetRequest;
import org.elasticsearch.action.get.MultiGetResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.search.fetch.subphase.FetchSourceContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Data
@Slf4j
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
public abstract class AbstractSummaryESInvoker
        extends AbstractInvoker<MultiGetRequest, MultiGetResponse, DataSet<Row>> {

    private static final Joiner LIST_JOINER = Joiner.on(",");

    public ESInvokeParam invokeParam;

    private ESDataSourceConfig esConfig;

    private String esSource;

    private Object service;

    public AbstractSummaryESInvoker() {
    }

    public AbstractSummaryESInvoker(String esSource) {
        this.esSource = esSource;
    }

    public AbstractSummaryESInvoker(ESDataSourceConfig esConfig) {
        this.esConfig = esConfig;
    }

    protected MultiGetRequest createMultiGetRequest() {
        List<String> itemIds = invokeParam.getPkItemList();
        MultiGetRequest request = new MultiGetRequest();
        for (String itemId : itemIds) {
            request.add(new MultiGetRequest.Item(invokeParam.getIndexName(), itemId)
                .fetchSourceContext(
                        new FetchSourceContext(true, invokeParam.getSummaryFields().toArray(new String[0]), null))
                .routing(itemId));
        }
        return request;
    }

    @Override
    public MultiGetRequest requestParse() {
        return createMultiGetRequest();
    }

    @Override
    public Opt16<DataSet<Row>> doInvoke() {
        if (esConfig != null) {
            service = BasicRecallDataSourceFactory.getDataSourceClient(BasicRecallDataSourceType.ES, esConfig);
            return super.doInvoke();
        }
        else {
            Opt16<ESDataSourceConfig> esConfigOpt = JsonUtils.getObjectFromGlobal(
                    RecConfigManager.getInstance().getGlobalConfig(), esSource, ESDataSourceConfig.class);
            if (esConfigOpt.isPresent()) {
                service = esConfigOpt
                    .map(config -> BasicRecallDataSourceFactory.getDataSourceClient(BasicRecallDataSourceType.ES,
                            config))
                    .orElseThrow(RuntimeException::new, "构建es client失败,esSource:" + esSource);
                return super.doInvoke();
            }
            else {
                LogUtil.error("Failed to get es config, dataSource:{}", esSource);
                return Opt16.empty();
            }
        }
    }

    @Override
    public Opt16<MultiGetResponse> invoke(MultiGetRequest request) {
        return Opt16.ofTry(() -> ((RestHighLevelClient) getService()).mget(request, RequestOptions.DEFAULT))
            .ifFail(e -> {
                String errorMsg = String.format("调用失败, es query:%s %s", request.toString(), e.getMessage());
                LogUtil.error(errorMsg, e);
                throw new RuntimeException(errorMsg);
            });
    }

    @Override
    public Opt16<DataSet<Row>> responseParse(Opt16<MultiGetResponse> responseOpt) {
        if (!responseOpt.isPresent()) {
            LogUtil.warn("response is empty!");
            return Opt16.ofNullable(DataSet.EMPTY_DS);
        }
        MultiGetResponse response = responseOpt.get();
        try {
            List<Row> items = new ArrayList<>();
            for (MultiGetItemResponse itemResponse : response) {
                GetResponse result = itemResponse.getResponse();
                if (result.isExists()) {
                    Map<String, Object> sourceMap = result.getSource();
                    Row r = parseSearchDocument(sourceMap);
                    r.setId(result.getId());
                    items.add(r);
                }
            }
            return Opt16.ofNullable(DataSet.toDS(items));
        }
        catch (Exception e) {
            String errorMsg = "ES multi get 业务错误: " + e.getMessage();
            LogUtil.error(errorMsg, e);
            throw new RuntimeException(errorMsg);
        }
    }

    protected abstract Row parseSearchDocument(Map<String, Object> sourceMap);

    @Override
    public String getDataSource() {
        return esSource;
    }

}
