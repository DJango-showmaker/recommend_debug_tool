package com.jd.gie.content.recall.basic.operator.utils.vearch;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Vearch Space 信息
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VearchSpaceInfo {

    /**
     * 空间名称
     */
    private String spaceName;

    /**
     * 数据库名称
     */
    private String dbName;

    /**
     * 文档数量
     */
    private Long docNum;

    /**
     * 分区数量
     */
    private Integer partitionNum;

    /**
     * 副本数量
     */
    private Integer replicaNum;

    /**
     * Schema 信息
     */
    private Schema schema;

    /**
     * 状态
     */
    private String status;

    /**
     * 分区列表
     */
    private List<Partition> partitions;

    /**
     * Schema 定义
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Schema {

        /**
         * 字段列表
         */
        private List<Field> fields;

    }

    /**
     * 字段定义
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Field {

        /**
         * 字段名称
         */
        private String name;

        /**
         * 字段类型（string/long/vector等）
         */
        private String type;

        /**
         * 向量维度（仅 vector 类型有效）
         */
        private Integer dimension;

        /**
         * 索引配置
         */
        private Index index;

    }

    /**
     * 索引定义
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Index {

        /**
         * 索引名称
         */
        private String name;

        /**
         * 索引类型（SCALAR/HNSW/IVFPQ等）
         */
        private String type;

        /**
         * 索引参数
         */
        private Map<String, Object> params;

    }

    /**
     * 分区信息
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Partition {

        /**
         * 分区ID
         */
        private Integer pid;

        /**
         * 分区名称
         */
        private String name;

        /**
         * 文档数量
         */
        private Long docNum;

        /**
         * 副本数量
         */
        private Integer replicaNum;

        /**
         * 状态
         */
        private Integer status;

        /**
         * 颜色状态
         */
        private String color;

        /**
         * IP地址
         */
        private String ip;

        /**
         * 节点ID
         */
        private Integer nodeId;

        /**
         * 索引状态
         */
        private Integer indexStatus;

        /**
         * 备份状态
         */
        private Integer backupStatus;

        /**
         * 索引文档数
         */
        private Long indexNum;

        /**
         * 最大文档ID
         */
        private Long maxDocid;

    }

}
