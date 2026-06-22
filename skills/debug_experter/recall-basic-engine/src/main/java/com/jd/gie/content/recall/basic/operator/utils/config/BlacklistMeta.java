package com.jd.gie.content.recall.basic.operator.utils.config;

import lombok.Data;

@Data
public class BlacklistMeta {

    private String dim;

    private String dataSource;

    private String jimdbKey;

    private Boolean enabled = Boolean.TRUE;

    /**
     * 单个黑名单刷新周期，单位毫秒。未配置时使用全局默认值。
     */
    private Long refreshIntervalMs;

}
