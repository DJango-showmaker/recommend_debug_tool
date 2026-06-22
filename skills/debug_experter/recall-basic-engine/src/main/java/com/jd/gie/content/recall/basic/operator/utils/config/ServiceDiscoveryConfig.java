package com.jd.gie.content.recall.basic.operator.utils.config;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 服务发现配置
 *
 * @author pzl
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ServiceDiscoveryConfig {

    // /**
    // * 服务名称（接口名称）
    // * 例如: com.jd.test.restapi
    // */
    // private String service;

    /**
     * 服务别名 例如: test, prod
     */
    private String alias;

    /**
     * 协议类型 ProtocolEnum.http: HTTP 协议 ProtocolEnum.rest: REST 协议 ProtocolEnum.jsf: JSF 协议
     */
    // @Builder.Default
    // private ProtocolEnum protocol = ProtocolEnum.http; // 默认 HTTP
    //
    // @Builder.Default
    // private String idex = "i.jsf.jd.com";
    /**
     * 是否自动上线订阅
     */
    @Builder.Default
    private Boolean autoOnline = true;

}
