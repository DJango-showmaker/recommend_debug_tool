package com.jd.gie.content.recall.basic.operator.utils;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.jd.gie.content.recall.basic.operator.third.es.BasicRecallDataSourceFactory;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.framework.common.config.operators.JimDbConfig;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.jim.cli.Cluster;
import com.jd.jsf.gd.util.StringUtils;
import com.jd.laf.binding.annotation.JsonConverter;
import com.jd.laf.config.spring.annotation.LafValue;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Component
public class LogWhiteListUtils implements ApplicationRunner {

    private static final String INNER_PIN_KEY_FORMAT = "log_jders_pins_Group_";

    private Set<String> innerPinSets;

    private Random random = new Random(System.currentTimeMillis());

    @Value("${recall.basic.inner.pin.jim.client:dataSource/jimDb[cluster28974]}")
    private String innerPinClientStr;

    @Value("${recall.basic.inner.pin.group.max:1000}")
    private int keyGroupMax;

    @LafValue("content_recall_basic_pv_log_whitelist")
    @JsonConverter(isSupportGeneric = true)
    @Setter
    private Set<String> pvLogWhites;

    @LafValue("content_recall_basic_pv_log_sample_ratio")
    @Setter
    private int pvLogSampleRatio = 0;

    @LafValue("content_recall_basic_biz_counter_log_sample_ratio")
    @Setter
    private int bizCounterLogSampleRatio = 0;

    @LafValue("content_recall_basic_biz_recall_trace_log_sample_ratio")
    @Setter
    private int bizRecallTraceLogSampleRatio = 0;

    public boolean needLog(String key) {
        if (key == null) {
            return false;
        }
        return (innerPinSets != null && innerPinSets.contains(key))
                || (pvLogWhites != null && pvLogWhites.contains(key) || random.nextInt(100) < pvLogSampleRatio)
                || key.startsWith("webchatTest");
    }

    // 多路召回数量计数日志采样
    public boolean needBizCounterLog() {
        return random.nextInt(100) < bizCounterLogSampleRatio;
    }

    public boolean needBizRecallTraceLog() {
        return random.nextInt(100) < bizRecallTraceLogSampleRatio;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        log.info("read inner pin cache");
        try {
            cacheData();
        }
        catch (Exception e) {
            log.error("update cache error:", e);
        }
    }

    @PostConstruct
    public void initCacheData() {
        innerPinSets = new HashSet<>();
    }

    @Scheduled(fixedRate = 300 * 1000)
    public void updateCacheScheduled() {
        try {
            cacheData();
        }
        catch (Exception e) {
            log.error("update cache error:", e);
        }
    }

    private void cacheData() {
        Opt16<JimDbConfig> configOpt = JsonUtils.getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(),
                innerPinClientStr, JimDbConfig.class);
        Cluster contentJimClient;
        if (configOpt.isPresent()) {
            contentJimClient = configOpt
                .map(config -> BasicRecallDataSourceFactory
                    .<Cluster>getDataSourceClient(BasicRecallDataSourceType.JIMDB, config))
                .orElseThrow(RuntimeException::new, "构建jimdb client失败, dataSource:" + innerPinClientStr);
        }
        else {
            contentJimClient = null;
        }
        if (contentJimClient == null) {
            log.error("inner pin jim client is null");
            return;
        }

        Set<String> results = new HashSet<>(1000000);
        int i = 0;
        while (i < keyGroupMax) {
            String key = INNER_PIN_KEY_FORMAT + i;
            try {
                String result = RetryUtils.execute(3, 5, () -> contentJimClient.get(key));
                if (StringUtils.isNotEmpty(result)) {
                    JSONArray obj = JSON.parseArray(result);
                    results.addAll(obj.stream().map(Object::toString).collect(Collectors.toList()));
                }
            }
            catch (Exception ignored) {
            }
            ++i;
        }
        innerPinSets = results;
    }

}
