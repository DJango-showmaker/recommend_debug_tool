package com.jd.gie.content.recall.basic.operator.utils.vearch;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Vearch 别名操作响应
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VearchAliasResponse {

    /**
     * 是否成功
     */
    private boolean success;

    /**
     * 错误信息
     */
    private String errorMessage;

    /**
     * 请求ID
     */
    private String requestId;

    /**
     * 响应数据
     */
    private AliasData data;

    /**
     * 别名数据
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AliasData {

        /**
         * 别名名称
         */
        private String name;

        /**
         * 数据库名称
         */
        private String dbName;

        /**
         * 空间名称
         */
        private String spaceName;

    }

    /**
     * 成功响应
     */
    public static VearchAliasResponse success(AliasData data, String requestId) {
        return VearchAliasResponse.builder().success(true).data(data).requestId(requestId).build();
    }

    /**
     * 失败响应
     */
    public static VearchAliasResponse failed(String errorMessage) {
        return VearchAliasResponse.builder().success(false).errorMessage(errorMessage).build();
    }

}
