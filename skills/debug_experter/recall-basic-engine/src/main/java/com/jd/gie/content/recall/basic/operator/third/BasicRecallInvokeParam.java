package com.jd.gie.content.recall.basic.operator.third;

import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.data.JimDBValuePatternFormat;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.framework.infrastructure.third.JimDbMGetInvoker;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;

@Data
@Accessors(fluent = true)
public class BasicRecallInvokeParam extends JimDbMGetInvoker.InvokerParam {

    private int triggerCount;

    private String triggerSortStrategy;

    private int triggerCountPerKey;

    // 每条 triggerKey 召回出来的 item 内部排序方式，仅当 triggerCountPerKey>0
    // 且发生截断时生效。rank=按分数排序取前N个，random=随机取N个
    private String triggerCountPerKeySortStrategy;

    /** 每条 key 分段取数+排序/抽样+合并的细粒度配置；非空且 segments 非空时优先于 triggerCountPerKeySortStrategy */
    private TriggerPerKeyDetailConfig triggerPerKeyDetailConfig;

    // 召回排序策略 index rank random
    private String recallSortStrategy;

    private int matchCount;

    private MaterialItems triggerItems;

    private MaterialItems recallItems;

    private Map<String, TriggerItem> triggerSourceMap;

    private Map<String, BasicRecallItem> recallItemSourceMap;

    private TriggerType triggerType;

    // match
    private Integer matchPriority;

    private String matchName;

    // jim db value 格式
    private JimDBValuePatternFormat valuePatternFormat;

    private Map<String, Map<String, Object>> keySourceMap = new HashMap<>();

    private Set<String> extraFields;

    private boolean outputDefaultExtraFields;

    private String poolIdKey;

    private Map<String, Object> rowConfig;

    private Function<String, Object> jimResultConverter;

    private CommonRecallConfig recallConfig;

    private Map<String, BiFunction<JimDbMGetInvoker.InvokerParam, SimpleDoc, Object>> basicRecallKeyReplace;

    public Map<String, BiFunction<JimDbMGetInvoker.InvokerParam, SimpleDoc, Object>> basicRecallKeyReplace() {
        return this.basicRecallKeyReplace;
    }

}
