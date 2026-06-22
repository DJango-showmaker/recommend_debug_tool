package com.jd.gie.content.recall.basic.operator.utils.vearch;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Vearch API 响应 DTO 封装 Vearch 数据库的标准响应格式
 */
@AllArgsConstructor
@NoArgsConstructor
@Data
public class VearchResponseDTO<T> {

    /**
     * 响应状态码 0: 成功 非0: 失败
     */
    private Integer code;

    @JSONField(name = "request_id")
    private String requestId;

    /**
     * 响应消息
     */
    private String msg;

    /**
     * 响应数据
     */
    private T data;

    /**
     * 请求耗时（毫秒）
     */
    @JSONField(name = "took")
    private Long took;

    /**
     * 是否超时
     */
    @JSONField(name = "timed_out")
    private Boolean timedOut;

    /**
     * 分片信息
     */
    @JSONField(name = "_shards")
    private ShardInfo shards;

    /**
     * 查询/搜索响应数据
     */
    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    public static class QueryData {

        /**
         * 总命中数
         */
        private Long total;

        /**
         * 文档列表
         */
        private List<Map<String, Object>> documents;

    }

    /**
     * 文档命中结果
     */
    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    public static class DocumentHit {

        /**
         * 文档ID
         */
        @JSONField(name = "_id")
        private String id;

        /**
         * 相似度评分
         */
        @JSONField(name = "_score")
        private Float score;

        /**
         * 文档来源数据
         */
        @JSONField(name = "_source")
        private Map<String, Object> source;

        /**
         * 索引名称
         */
        @JSONField(name = "_index")
        private String index;

        /**
         * 文档类型
         */
        @JSONField(name = "_type")
        private String type;

        /**
         * 向量字段信息
         */
        private Map<String, Object> fields;

    }

    /**
     * 插入/更新响应数据
     */
    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    public static class UpsertData {

        /**
         * 总处理数量
         */
        private Integer total;

        /**
         * 成功数量
         */
        private Integer successful;

        /**
         * 失败数量
         */
        private Integer failed;

        /**
         * 处理详情
         */
        @JSONField(name = "document_ids")
        private List<UpsertItem> items;

    }

    /**
     * 插入/更新项详情
     */
    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    public static class UpsertItem {

        /**
         * 文档ID
         */
        @JSONField(name = "_id")
        private String id;

        /**
         * 业务错误码（内层）
         */
        private Integer code;

        /**
         * 业务错误信息（内层）
         */
        private String msg;

        /**
         * 操作状态
         */
        private String status;

        /**
         * 错误信息
         */
        private String error;

        /**
         * 操作结果
         */
        private String result;

    }

    /**
     * 删除响应数据
     */
    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    public static class DeleteData {

        /**
         * 删除数量
         */
        private Integer deleted;

        /**
         * 处理详情
         */
        private List<DeleteItem> items;

    }

    /**
     * 删除项详情
     */
    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    public static class DeleteItem {

        /**
         * 文档ID
         */
        @JSONField(name = "_id")
        private String id;

        /**
         * 删除状态
         */
        private String status;

        /**
         * 错误信息
         */
        private String error;

    }

    /**
     * 分片信息
     */
    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    public static class ShardInfo {

        /**
         * 总分片数
         */
        private Integer total;

        /**
         * 成功分片数
         */
        private Integer successful;

        /**
         * 跳过分片数
         */
        private Integer skipped;

        /**
         * 失败分片数
         */
        private Integer failed;

    }

    /**
     * 统计信息
     */
    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    public static class StatsData {

        /**
         * 文档数量
         */
        @JSONField(name = "doc_count")
        private Long docCount;

        /**
         * 索引大小
         */
        @JSONField(name = "index_size")
        private Long indexSize;

        /**
         * 向量维度
         */
        private Integer dimension;

        /**
         * 其他统计信息
         */
        private Map<String, Object> stats;

    }

    /**
     * 搜索响应数据
     */
    @AllArgsConstructor
    @NoArgsConstructor
    @Data
    public static class SearchData {

        /**
         * 总命中数
         */
        private Long total;

        /**
         * 最大评分
         */
        @JSONField(name = "max_score")
        private Float maxScore;

        /**
         * 文档列表
         */
        private List<List<Map<String, Object>>> documents;

        /**
         * 是否超时
         */
        @JSONField(name = "is_timeout")
        private Boolean isTimeout;

        /**
         * 耗时
         */
        private Long took;

    }

    /**
     * 判断响应是否成功
     * @return true: 成功, false: 失败
     */
    public boolean isSuccess() {
        return code != null && code == 0;
    }

    /**
     * 获取错误信息
     * @return 错误信息
     */
    public String getErrorMessage() {
        if (isSuccess()) {
            return null;
        }
        return msg != null ? msg : "Unknown error";
    }

}