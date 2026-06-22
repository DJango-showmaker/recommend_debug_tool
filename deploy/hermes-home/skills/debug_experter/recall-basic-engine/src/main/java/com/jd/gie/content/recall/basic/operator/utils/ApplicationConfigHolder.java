package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.fastjson.JSON;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.Map;

@Getter
@Component
@Slf4j
public class ApplicationConfigHolder {

    @Value("${recallCommonJsfServiceAlias:}")
    private String serviceJsfAliasStr;

    private Map<String, String> serviceAliasMap;

    public String getServiceAlias(String serviceName) {
        if (serviceName == null || serviceAliasMap == null) {
            LogUtil.warn("serviceName or serviceAliasMap is null, serviceName={}", serviceName);
            return null;
        }
        String alias = serviceAliasMap.get(serviceName);
        if (alias == null) {
            LogUtil.warn("not found service name alias config, {}", serviceName);
        }
        return alias;
    }

    @PostConstruct
    private void initAlias() {
        try {
            if (serviceJsfAliasStr != null && !serviceJsfAliasStr.isEmpty()) {
                serviceAliasMap = JSON.parseObject(serviceJsfAliasStr, Map.class);
            }
        }
        catch (Exception e) {
            LogUtil.error("initAlias parse serviceJsfAliasStr error, serviceJsfAliasStr={}", serviceJsfAliasStr, e);
            throw e;
        }
    }

}