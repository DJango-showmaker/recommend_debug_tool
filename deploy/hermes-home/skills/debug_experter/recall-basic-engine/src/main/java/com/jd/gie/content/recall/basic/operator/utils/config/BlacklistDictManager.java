package com.jd.gie.content.recall.basic.operator.utils.config;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.TypeReference;
import com.jd.gie.content.recall.basic.model.BasicRecallDataSourceType;
import com.jd.gie.content.recall.basic.operator.third.es.BasicRecallDataSourceFactory;
import com.jd.gie.content.recall.basic.operator.utils.BeansHolder;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.config.operators.JimDbConfig;
import com.jd.gie.framework.common.util.JsonUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.framework.infrastructure.common.RecConfigManager;
import com.jd.jim.cli.Cluster;
import com.jd.laf.config.spring.annotation.LafValue;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 黑名单字典常驻缓存: 1. DUCC 维护 key -> meta 2. globalConfig 维护 dataSource 对应的 JimDbConfig 3.
 * JimDB value 维护实际黑名单内容，格式固定为逗号分隔字符串
 */
@Slf4j
@Component
public class BlacklistDictManager {

    static final String BLACKLIST_CONFIG_KEY = "blacklist.dict.config";

    @Value("${recall.basic.blacklist.refresh.ms:300000}")
    private long defaultRefreshIntervalMs;

    @Value("${recall.basic.blacklist.refresh.fail.retry.ms:10000}")
    private long failedRefreshRetryIntervalMs;

    @Autowired
    private BeansHolder beansHolder;

    private volatile Map<String, BlacklistMeta> metaMap = new ConcurrentHashMap<>();

    private volatile Map<String, Set<String>> valueCache = new ConcurrentHashMap<>();

    private final Map<String, Long> nextRefreshTimeMap = new ConcurrentHashMap<>();

    @LafValue(key = BLACKLIST_CONFIG_KEY)
    public void onBlacklistConfigChange(String configJson) {
        refreshMeta(configJson);
    }

    @Scheduled(fixedDelayString = "${recall.basic.blacklist.refresh.check.ms:10000}")
    public void refreshExpiredBlacklistValues() {
        Map<String, BlacklistMeta> snapshot = metaMap;
        if (snapshot.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Map.Entry<String, BlacklistMeta> entry : snapshot.entrySet()) {
            String blacklistKey = entry.getKey();
            BlacklistMeta meta = entry.getValue();
            if (meta == null || Boolean.FALSE.equals(meta.getEnabled())) {
                continue;
            }
            long nextRefreshTime = nextRefreshTimeMap.getOrDefault(blacklistKey, 0L);
            if (now < nextRefreshTime) {
                continue;
            }
            refreshSingleKey(blacklistKey, meta, false);
        }
    }

    public Set<String> getBlacklist(String blacklistKey) {
        if (StringUtils.isBlank(blacklistKey)) {
            return Collections.emptySet();
        }
        return valueCache.getOrDefault(blacklistKey.trim(), Collections.emptySet());
    }

    public String getBlacklistDim(String blacklistKey) {
        if (StringUtils.isBlank(blacklistKey)) {
            return null;
        }
        BlacklistMeta meta = metaMap.get(blacklistKey.trim());
        return meta == null ? null : meta.getDim();
    }

    public BlacklistMeta getMeta(String blacklistKey) {
        if (StringUtils.isBlank(blacklistKey)) {
            return null;
        }
        return metaMap.get(blacklistKey.trim());
    }

    void refreshMeta(String configJson) {
        if (StringUtils.isBlank(configJson)) {
            log.warn("blacklist config is blank, clear all cached blacklist meta and values");
            metaMap = new ConcurrentHashMap<>();
            valueCache = new ConcurrentHashMap<>();
            nextRefreshTimeMap.clear();
            return;
        }

        Map<String, BlacklistMeta> parsedMap;
        try {
            parsedMap = JSON.parseObject(configJson, new TypeReference<Map<String, BlacklistMeta>>() {
            });
        }
        catch (Exception e) {
            log.error("parse blacklist config failed, raw={}", configJson, e);
            return;
        }

        if (parsedMap == null) {
            parsedMap = new ConcurrentHashMap<>();
        }

        Map<String, BlacklistMeta> normalizedMap = new ConcurrentHashMap<>();
        for (Map.Entry<String, BlacklistMeta> entry : parsedMap.entrySet()) {
            String blacklistKey = StringUtils.trimToNull(entry.getKey());
            BlacklistMeta meta = entry.getValue();
            if (blacklistKey == null || meta == null) {
                continue;
            }
            normalizedMap.put(blacklistKey, meta);
        }

        Map<String, BlacklistMeta> oldMetaMap = metaMap;
        metaMap = normalizedMap;

        valueCache.keySet().removeIf(key -> !normalizedMap.containsKey(key));
        nextRefreshTimeMap.keySet().removeIf(key -> !normalizedMap.containsKey(key));

        int changedCount = 0;
        for (Map.Entry<String, BlacklistMeta> entry : normalizedMap.entrySet()) {
            boolean changed = isMetaChanged(oldMetaMap.get(entry.getKey()), entry.getValue());
            if (changed) {
                changedCount++;
            }
            if (Boolean.FALSE.equals(entry.getValue().getEnabled())) {
                valueCache.remove(entry.getKey());
                nextRefreshTimeMap.remove(entry.getKey());
                log.info("blacklist disabled, drop cached value. blacklistKey={}, dim={}", entry.getKey(),
                        entry.getValue().getDim());
                continue;
            }
            if (changed || !valueCache.containsKey(entry.getKey())) {
                refreshSingleKey(entry.getKey(), entry.getValue(), true);
            }
        }

        log.info("refresh blacklist meta done, metaSize={}, cacheSize={}, changedKeyCount={}", normalizedMap.size(),
                valueCache.size(), changedCount);
    }

    private boolean isMetaChanged(BlacklistMeta oldMeta, BlacklistMeta newMeta) {
        if (oldMeta == null) {
            return true;
        }
        if (newMeta == null) {
            return true;
        }
        return !StringUtils.equals(oldMeta.getDim(), newMeta.getDim())
                || !StringUtils.equals(oldMeta.getDataSource(), newMeta.getDataSource())
                || !StringUtils.equals(oldMeta.getJimdbKey(), newMeta.getJimdbKey())
                || !java.util.Objects.equals(oldMeta.getEnabled(), newMeta.getEnabled())
                || !java.util.Objects.equals(oldMeta.getRefreshIntervalMs(), newMeta.getRefreshIntervalMs());
    }

    private void refreshSingleKey(String blacklistKey, BlacklistMeta meta, boolean forceFromDucc) {
        Set<String> oldBlacklistSet = valueCache.get(blacklistKey);
        if (StringUtils.isAnyBlank(meta.getDim(), meta.getDataSource(), meta.getJimdbKey())) {
            log.warn("blacklist meta incomplete, key={}, meta={}", blacklistKey, meta);
            valueCache.remove(blacklistKey);
            nextRefreshTimeMap.remove(blacklistKey);
            return;
        }
        if (!isRuntimeDependencyReady()) {
            scheduleRefreshRetry(blacklistKey);
            log.warn("defer blacklist refresh because runtime dependency is not ready, blacklistKey={}, meta={}",
                    blacklistKey, meta);
            return;
        }

        try {
            String rawValue = loadJimdbValue(meta.getDataSource(), meta.getJimdbKey());
            Set<String> parsedValues = parseBlacklistValue(rawValue);
            valueCache.put(blacklistKey, parsedValues);
            nextRefreshTimeMap.put(blacklistKey, System.currentTimeMillis() + resolveRefreshIntervalMs(meta));
            log.info("refresh blacklist value done, blacklistKey={}, dim={}, size={}, trigger={}", blacklistKey,
                    meta.getDim(), parsedValues.size(), forceFromDucc ? "ducc" : "scheduled");
        }
        catch (Exception e) {
            log.error("refresh blacklist value failed, blacklistKey={}, meta={}", blacklistKey, meta, e);
            if (oldBlacklistSet == null) {
                valueCache.remove(blacklistKey);
            }
            scheduleRefreshRetry(blacklistKey);
        }
    }

    private long resolveRefreshIntervalMs(BlacklistMeta meta) {
        if (meta != null && meta.getRefreshIntervalMs() != null && meta.getRefreshIntervalMs() > 0) {
            return meta.getRefreshIntervalMs();
        }
        return defaultRefreshIntervalMs;
    }

    private long resolveFailedRefreshRetryIntervalMs() {
        return failedRefreshRetryIntervalMs > 0 ? failedRefreshRetryIntervalMs : 10000;
    }

    private void scheduleRefreshRetry(String blacklistKey) {
        long retryIntervalMs = resolveFailedRefreshRetryIntervalMs();
        nextRefreshTimeMap.put(blacklistKey, System.currentTimeMillis() + retryIntervalMs);
        log.warn("schedule blacklist refresh retry, blacklistKey={}, retryAfterMs={}", blacklistKey, retryIntervalMs);
    }

    private boolean isRuntimeDependencyReady() {
        return beansHolder != null && beansHolder.getEnvHolder() != null;
    }

    protected String loadJimdbValue(String dataSource, String jimdbKey) {
        Opt16<JimDbConfig> configOpt = JsonUtils.getObjectFromGlobal(RecConfigManager.getInstance().getGlobalConfig(),
                dataSource, JimDbConfig.class);
        if (!configOpt.isPresent()) {
            LogUtil.error("Failed to get jimdb config, dataSource:{}", dataSource);
            throw new IllegalStateException("jimdb config not found, dataSource=" + dataSource);
        }
        Cluster client = configOpt
            .map(config -> BasicRecallDataSourceFactory.<Cluster>getDataSourceClient(BasicRecallDataSourceType.JIMDB,
                    config))
            .orElseThrow(RuntimeException::new, "构建jimdb client失败, dataSource:" + dataSource);
        return client.get(jimdbKey);
    }

    static Set<String> parseBlacklistValue(String rawValue) {
        if (StringUtils.isBlank(rawValue)) {
            return Collections.emptySet();
        }
        Set<String> parsed = Arrays.stream(rawValue.split(","))
            .map(String::trim)
            .filter(StringUtils::isNotBlank)
            .collect(Collectors.toCollection(HashSet::new));
        return Collections.unmodifiableSet(parsed);
    }

}
