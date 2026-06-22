package com.jd.gie.content.recall.basic.operator.utils.vearch;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Vearch Space Schema 配置 用于创建新的 Space
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VearchSpaceSchema {

    /**
     * Space 名称
     */
    private String name;

    /**
     * 字段列表
     */
    private List<FieldConfig> fields;

    /**
     * 副本数量
     */
    @JSONField(name = "replica_num")
    private Integer replicaNum;

    /**
     * 分区数量
     */
    @JSONField(name = "partition_num")
    private Integer partitionNum;

    /**
     * 字段配置
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FieldConfig {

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
        private IndexConfig index;

    }

    /**
     * 索引配置
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class IndexConfig {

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
     * 从 VearchSpaceInfo 转换为 VearchSpaceSchema
     * @param spaceInfo Space 信息
     * @return Schema 配置
     */
    public static VearchSpaceSchema fromSpaceInfo(VearchSpaceInfo spaceInfo) {
        if (spaceInfo == null) {
            return null;
        }

        VearchSpaceSchemaBuilder builder = VearchSpaceSchema.builder()
            .name(spaceInfo.getSpaceName())
            .replicaNum(spaceInfo.getReplicaNum())
            .partitionNum(spaceInfo.getPartitionNum());

        // 转换字段
        if (spaceInfo.getSchema() != null && spaceInfo.getSchema().getFields() != null) {
            List<FieldConfig> fields = spaceInfo.getSchema()
                .getFields()
                .stream()
                .map(VearchSpaceSchema::convertField)
                .collect(Collectors.toList());
            builder.fields(fields);
        }

        return builder.build();
    }

    /**
     * 转换字段
     */
    private static FieldConfig convertField(VearchSpaceInfo.Field field) {
        FieldConfig.FieldConfigBuilder fieldBuilder = FieldConfig.builder()
            .name(field.getName())
            .type(field.getType())
            .dimension(field.getDimension());

        // 转换索引
        if (field.getIndex() != null) {
            IndexConfig indexConfig = IndexConfig.builder()
                .name(field.getIndex().getName())
                .type(field.getIndex().getType())
                .params(field.getIndex().getParams())
                .build();
            fieldBuilder.index(indexConfig);
        }

        return fieldBuilder.build();
    }

    /**
     * 创建标准的 HNSW 向量字段配置
     * @param fieldName 字段名
     * @param dimension 维度
     * @param metricType 度量类型（InnerProduct/L2等）
     * @param nlinks 链接数
     * @param efConstruction 构建参数
     * @return 字段配置
     */
    public static FieldConfig createHnswVectorField(String fieldName, int dimension, String metricType, int nlinks,
            int efConstruction) {
        Map<String, Object> params = new java.util.HashMap<>();
        params.put("metric_type", metricType);
        params.put("nlinks", nlinks);
        params.put("efConstruction", efConstruction);
        params.put("has_ip_graph", true);

        return FieldConfig.builder()
            .name(fieldName)
            .type("vector")
            .dimension(dimension)
            .index(IndexConfig.builder().name("gamma").type("HNSW").params(params).build())
            .build();
    }

    /**
     * 创建标量字段配置
     * @param fieldName 字段名
     * @param fieldType 字段类型（string/long等）
     * @return 字段配置
     */
    public static FieldConfig createScalarField(String fieldName, String fieldType) {
        return FieldConfig.builder()
            .name(fieldName)
            .type(fieldType)
            .index(IndexConfig.builder().name(fieldName).type("SCALAR").build())
            .build();
    }

}
