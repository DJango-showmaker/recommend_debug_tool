package com.jd.gie.content.recall.basic.operator.utils.vearch;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Vearch 创建 Space 响应
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VearchCreateSpaceResponse {

    /**
     * Space ID
     */
    private Integer id;

    /**
     * Space 名称
     */
    private String name;

    /**
     * 资源名称
     */
    @JSONField(name = "resource_name")
    private String resourceName;

    /**
     * 版本
     */
    private Integer version;

    /**
     * 数据库 ID
     */
    @JSONField(name = "db_id")
    private Integer dbId;

    /**
     * 是否启用
     */
    private Boolean enabled;

    /**
     * 分区列表
     */
    private List<PartitionInfo> partitions;

    /**
     * 分区数量
     */
    @JSONField(name = "partition_num")
    private Integer partitionNum;

    /**
     * 副本数量
     */
    @JSONField(name = "replica_num")
    private Integer replicaNum;

    /**
     * 字段列表
     */
    private List<FieldInfo> fields;

    /**
     * 索引配置
     */
    private IndexInfo index;

    /**
     * Space 属性
     */
    @JSONField(name = "space_properties")
    private Map<String, PropertyInfo> spaceProperties;

    /**
     * 分区信息
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PartitionInfo {

        /**
         * 分区 ID
         */
        private Integer id;

        /**
         * 分区名称
         */
        private String name;

        /**
         * Space ID
         */
        @JSONField(name = "space_id")
        private Integer spaceId;

        /**
         * 数据库 ID
         */
        @JSONField(name = "db_id")
        private Integer dbId;

        /**
         * 分区槽位
         */
        @JSONField(name = "partition_slot")
        private Integer partitionSlot;

        /**
         * 副本节点列表
         */
        private List<Integer> replicas;

        /**
         * 资源是否耗尽
         */
        private Boolean resourceExhausted;

    }

    /**
     * 字段信息
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FieldInfo {

        /**
         * 字段名称
         */
        private String name;

        /**
         * 字段类型
         */
        private String type;

        /**
         * 向量维度
         */
        private Integer dimension;

        /**
         * 索引配置
         */
        private IndexInfo index;

    }

    /**
     * 索引信息
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IndexInfo {

        /**
         * 索引名称
         */
        private String name;

        /**
         * 索引类型
         */
        private String type;

        /**
         * 索引参数
         */
        private Map<String, Object> params;

    }

    /**
     * 属性信息
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PropertyInfo {

        /**
         * 字段类型编码
         */
        @JSONField(name = "field_type")
        private Integer fieldType;

        /**
         * 字段类型
         */
        private String type;

        /**
         * 索引配置
         */
        private IndexInfo index;

        /**
         * 向量维度
         */
        private Integer dimension;

        /**
         * 选项
         */
        private Integer option;

    }

}
