package com.jd.gie.content.recall.basic.operator.utils.vearch;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;

/**
 * 别名实际指向的 space 信息 对应响应中的 data 字段： { "name": "live_cover_image_emb_hnsw_alias",
 * "db_name": "db", "space_name": "live_cover_image_emb_hnsw_20260104" }
 */
@Data
public class VearchAliasMapping {

    /**
     * 别名名称，例如：live_cover_image_emb_hnsw_alias
     */
    private String name;

    /**
     * 数据库名称，对应 JSON 中的 db_name
     */
    @JSONField(name = "db_name")
    private String dbName;

    /**
     * 真实表（space）名称，对应 JSON 中的 space_name
     */
    @JSONField(name = "space_name")
    private String spaceName;

}
