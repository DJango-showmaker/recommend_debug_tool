package com.jd.gie.content.recall.basic.model;

import com.jd.gie.framework.common.config.operators.DataSourceConfig;
import lombok.Data;

@Data
public class VearchDataSourceConfig implements DataSourceConfig {

    private String vearchAddress;

    private String authenic;

    private String userName;

    private String password;

    private HttpConfig httpConfig;

}
