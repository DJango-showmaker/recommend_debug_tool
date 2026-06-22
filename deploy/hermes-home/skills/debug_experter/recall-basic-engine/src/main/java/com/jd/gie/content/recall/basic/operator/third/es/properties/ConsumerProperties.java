package com.jd.gie.content.recall.basic.operator.third.es.properties;

import com.jd.laf.binding.annotation.JsonConverter;
import com.jd.laf.config.spring.annotation.LafValue;
import lombok.Data;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Data
public class ConsumerProperties {

    @Data
    public static class ESHost {

        public String host;

        public int port;

    }

    @Data
    public static class ESConfig {

        public String username;

        public String password;

        public int connectTimeout = 40;

        public int socketTimeout = 400;

        public int connectionRequestTimeout = 400;

        public int ioThreadCount = 40;

        public List<ESHost> hosts;

    }

    @LafValue(name = "consumerConfig", key = "es.hosts")
    @JsonConverter(isSupportGeneric = true)
    private ESConfig esConfig;

}
