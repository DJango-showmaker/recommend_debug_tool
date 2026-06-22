package com.jd.gie.content.recall.basic.model;

import com.jd.gie.framework.common.config.operators.DataSourceConfig;
import com.jd.gie.framework.common.config.operators.FeatureSourceConfig;
import com.jd.gie.framework.common.config.operators.JsfConfig;
import lombok.Data;

@Data
public class UADSDataSourceConfig extends FeatureSourceConfig implements DataSourceConfig {

    private String uads_sdk_service_jsf_alias;

    private String serviceType;

    private String env;

    private String duccEnv;

    private String clusterRoom;

    private int queryBatchSize;

    private String queryTimeout;

}
