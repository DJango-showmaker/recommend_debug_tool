package com.jd.gie.content.recall.basic.operator.third;

import com.jd.gie.content.recall.basic.model.data.ESRecallItem;
import com.jd.gie.content.recall.basic.model.ESDataSourceConfig;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.search.SearchHit;

@Data
@Slf4j
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
public class CommonESInvoker extends AbstractESInvoker {

    public CommonESInvoker() {
    }

    public CommonESInvoker(String esSource) {
        super(esSource);
    }

    public CommonESInvoker(ESDataSourceConfig esConfig) {
        super(esConfig);
    }

    protected SearchRequest createSearchRequest() {
        return super.createSearchRequest();
    }

    @Override
    protected ESRecallItem parseSearchDocument(SearchHit hit) {
        return super.parseSearchDocument(hit);
    }

}
