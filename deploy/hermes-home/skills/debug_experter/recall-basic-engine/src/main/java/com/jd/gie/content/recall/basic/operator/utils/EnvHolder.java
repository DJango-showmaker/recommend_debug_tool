package com.jd.gie.content.recall.basic.operator.utils;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.Map;

@Component
@Slf4j
public class EnvHolder {

    private final static String DC_ENV_KEY = "JDOS_DATACENTER";

    private final static String PRE_ENV_KEY = "JDOS_ENV";

    @Getter
    private String curDC;

    @Getter
    private boolean isPre;

    @Getter
    private String clusterRoom;

    @Getter
    private String hostJsfAlias;

    @PostConstruct
    private void setEnvKeys() {
        Map<String, String> env = System.getenv();
        if (log.isDebugEnabled()) {
            env.forEach((key, value) -> {
                log.debug("env {}={}", key, value);
            });
        }
        curDC = env.getOrDefault(DC_ENV_KEY, null);
        isPre = "pre".equals(env.getOrDefault(PRE_ENV_KEY, null));
        clusterRoom = env.getOrDefault("CLUSTER_ROOM", "LF");
        hostJsfAlias = env.getOrDefault("JSF_ALIAS", null);
    }

}
