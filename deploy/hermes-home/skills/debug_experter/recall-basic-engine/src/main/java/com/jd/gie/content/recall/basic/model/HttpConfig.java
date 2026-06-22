package com.jd.gie.content.recall.basic.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.SerializationUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class HttpConfig implements Serializable {

    private static final long serialVersionUID = 1L;

    private String version;

    private String url;

    private Integer connTimeoutMs;

    private Integer readTimeoutMs;

    private Integer callTimeoutMs;

    private Map<String, String> headers = new HashMap<>();

    // 获取结果的jsonPath
    private String rspStatusJsonPath;

    // ========== DongRegistry 服务发现配置（可选） ==========
    /**
     * 是否启用 DongRegistry 服务发现 如果为 true，则忽略 url 字段，使用 registryService + registryAlias
     * 进行服务发现
     */
    private Boolean enableRegistry = false;

    /**
     * 注册中心地址（例如: test.i.jsf.jd.local）
     */
    private String registryIndex = "i.jsf.jd.com";

    /**
     * 服务名称（Python 服务注册时的 iface）
     */
    private String registryService;

    /**
     * L 服务别名（Python 服务注册时的 alias）
     */
    private String registryAlias;

    /**
     * 接口路径（例如: /api/predict） 当启用 DongRegistry 时必填
     */
    private String registryPath = "/api/predict";

    public static boolean ok(HttpConfig httpConfig) {
        if (Objects.isNull(httpConfig)) {
            return false;
        }
        if (Boolean.TRUE.equals(httpConfig.getEnableRegistry()) && StringUtils.isNotBlank(httpConfig.getRegistryAlias())
                && StringUtils.isNotBlank(httpConfig.getRegistryIndex())
                && StringUtils.isNotBlank(httpConfig.getRegistryService())
                && StringUtils.isNotBlank(httpConfig.getRegistryPath())) {
            return true;
        }
        return StringUtils.isNotBlank(httpConfig.getUrl());
    }

    /**
     * 合并方法：使用 Commons Lang3 深拷贝
     */
    public static HttpConfig merge(HttpConfig highConfig, HttpConfig lowConfig) {
        if (Objects.isNull(highConfig) || Objects.isNull(lowConfig)) {
            return null;
        }
        // 深拷贝高优先级和低优先级配置（避免修改原对象）
        HttpConfig highCopy = SerializationUtils.clone(highConfig);
        HttpConfig lowCopy = SerializationUtils.clone(lowConfig);

        // 初始化合并结果
        HttpConfig merged = new HttpConfig();

        // 合并字段：高优先级非空用高，否则用低
        merged.setUrl(highConfig.getUrl());
        merged.setVersion(getMergedValue(highCopy.getVersion(), lowCopy.getVersion()));
        merged.setCallTimeoutMs(getMergedValue(highCopy.getCallTimeoutMs(), lowCopy.getCallTimeoutMs()));
        merged.setReadTimeoutMs(getMergedValue(highCopy.getReadTimeoutMs(), lowCopy.getReadTimeoutMs()));
        merged.setConnTimeoutMs(getMergedValue(highCopy.getConnTimeoutMs(), lowCopy.getConnTimeoutMs()));
        merged.setHeaders(getMergedValue(highCopy.getHeaders(), lowCopy.getHeaders()));
        merged.setRspStatusJsonPath(getMergedValue(highCopy.getRspStatusJsonPath(), lowCopy.getRspStatusJsonPath()));

        // 合并 DongRegistry 配置
        merged.setEnableRegistry(getMergedValue(highCopy.getEnableRegistry(), lowCopy.getEnableRegistry()));
        merged.setRegistryIndex(getMergedValue(highCopy.getRegistryIndex(), lowCopy.getRegistryIndex()));
        merged.setRegistryService(getMergedValue(highCopy.getRegistryService(), lowCopy.getRegistryService()));
        merged.setRegistryAlias(getMergedValue(highCopy.getRegistryAlias(), lowCopy.getRegistryAlias()));
        merged.setRegistryPath(getMergedValue(highCopy.getRegistryPath(), lowCopy.getRegistryPath()));

        return merged;
    }

    // 工具方法：高优先级非空用高，否则用低
    public static <T> T getMergedValue(T highValue, T lowValue) {
        return highValue != null ? highValue : lowValue;
    }

}
