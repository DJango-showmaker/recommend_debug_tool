package com.jd.gie.content.recall.basic.model;

import com.jd.gie.framework.common.config.operators.DataSourceConfig;
import lombok.Data;

@Data
public class ESDataSourceConfig implements DataSourceConfig {

    private int connectTimeOut;

    private int socketTimeOut;

    // 获取连接的超时时间
    private int connectionRequestTimeOut;

    // 最大连接数
    private int maxConnectNum;

    // 最大路由连接数
    private int maxConnectPerRoute;

    private String gatewayAddress;

    private String username;

    private String password;

}
