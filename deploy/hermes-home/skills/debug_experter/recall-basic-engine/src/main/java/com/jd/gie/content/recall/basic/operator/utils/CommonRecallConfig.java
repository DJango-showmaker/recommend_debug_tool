package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.data.CommonUADSItemAttrConfig;
import com.jd.gie.content.recall.basic.model.data.CommonUADSTriggerConfig;
import com.jd.gie.content.recall.basic.model.data.JimValueType;
import com.jd.gie.content.recall.basic.model.data.MultiSourceItemAttrConfig;
import com.jd.gie.content.recall.basic.operator.third.TriggerPerKeyDetailConfig;
import com.jd.gie.content.recall.basic.operator.third.TriggerType;
import com.jd.gie.framework.common.cache.CacheManager;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.config.enums.Type;
import lombok.Data;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Data
public class CommonRecallConfig {

    private String dataSourceParamName;

    private String keyPatternParamName;

    private String valuePatternParamName;

    private String keyPattern;

    private String valuePattern;

    private JimValueType jimValueType;

    private boolean useJimNewCache;

    private String dataSource;

    private Integer triggerCount;

    private String triggerCountParamName;

    private Map<String, Integer> multiTriggerCount;

    // trigger排序策略 rank index random
    private String triggerSortStrategy;

    private Integer shardNum;

    private Integer randomShardNum;

    private Integer randomShardResultNum;

    private TriggerType triggerType;

    private Type type;

    private Integer timeout = 0;

    private Integer batchSize;

    private String jimDbSource;

    private Boolean cache;

    private CacheManager.CacheConfig cacheConfig;

    private CacheManager.CacheConfig valuePatternCacheConfig;

    private CacheManager.CacheConfig keyPatternCacheConfig;

    // 单个trigger召回个数
    private Integer triggerCountPerKey;

    private String triggerCountPerKeyParamName;

    // 每条 triggerKey 召回出来的 item 内部排序方式：rank / index / random，仅 triggerCountPerKey>0 时有效
    private String triggerCountPerKeySortStrategy;

    // 每条 key 分段取数+排序/抽样+合并的细粒度配置；非空时优先于 triggerCountPerKeySortStrategy
    private TriggerPerKeyDetailConfig triggerPerKeyDetailConfig;

    // 召回value排序策略
    private String recallSortStrategy;

    private String sortDirection;

    private Integer matchCount;

    private String matchCountParamName;

    // 序列trigger
    private Map<String, Map<String, List<String>>> seqTriggerWeights;

    // 召回路优先级 值越小 优先级越高
    private Integer matchPriority;

    private Map<String, Integer> multiPriority;

    private String matchName;

    private String transScoreExpression;

    private boolean recallFilterByContent;

    private boolean recallFilterByAuthor;

    private boolean recallFilterBySku;

    private Map<String, String> recallFilterExtFields;

    private boolean useTriggerScore;

    private Set<String> extraFields;

    private boolean outputDefaultExtraFields;

    private String poolIdKey;

    private String versionInfoKey;

    private String versionInfoDataSource;

    private Integer versionInfoCacheSeconds;

    private Map<String, Object> rowConfig;

    private Object optionConfigKey;

    private CommonUADSTriggerConfig uadsTriggerConfig;

    private CommonUADSItemAttrConfig uadsItemAttrConfig;

    private MultiSourceItemAttrConfig multiSourceItemAttrConfig;

    private boolean ignoreFormatMissingValue;

    private boolean needDupExtData;

    private RecallExposureConfig recallExposureConfig;

    private String behaviorCountParamName;

    private String behaviorLimitParamName;

    private List<String> behaviorList;

    private Map<String, Integer> behaviorLimit;

    private Map<String, Double> behaviorTriggerScore;

    private Integer behaviorCount;

    private String playTimeLimitParamName;

    private List<String> behaviorSeq;

    private boolean filterContextData;

    private ProcessorType processorType;

    public String getDataSource(ProcessContext context) {
        if (dataSourceParamName != null) {
            return RequestUtils.getProcessContextValue(context, dataSourceParamName)
                .map(Object::toString)
                .orElse(dataSource);
        }
        else {
            return dataSource;
        }
    }

}
