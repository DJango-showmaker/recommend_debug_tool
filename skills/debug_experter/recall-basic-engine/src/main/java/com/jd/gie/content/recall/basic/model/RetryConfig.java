package com.jd.gie.content.recall.basic.model;

import com.google.common.collect.Lists;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 重试配置类
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RetryConfig implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 最大重试次数
     */
    private Integer maxRetryTimes = 0;

    /**
     * 需要重试的返回码列表
     */
    private List<Integer> retryCodeList = Lists.newArrayList();

    private List<Integer> retryHttpStatusCode = Lists.newArrayList();

    /**
     * 重试间隔时间（毫秒）
     */
    private Long retryIntervalMs = 200L;

}
