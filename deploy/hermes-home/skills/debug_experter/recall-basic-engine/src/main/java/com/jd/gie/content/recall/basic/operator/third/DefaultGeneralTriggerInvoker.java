package com.jd.gie.content.recall.basic.operator.third;

import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.config.ConstantsConfig;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.*;

@Slf4j
public class DefaultGeneralTriggerInvoker extends CommonJimDBInvoker {

    private boolean needSort;

    public DefaultGeneralTriggerInvoker() {
    }

    public DefaultGeneralTriggerInvoker(String jimDbSource, BasicRecallInvokeParam basicInvokeParam) {
        super(jimDbSource, basicInvokeParam);
    }

    @Override
    @NotNull
    protected Map<String, MatchDocs<SimpleDoc>> getStrTypedSourceMatchDocs(String[] keys) {
        List<String> values = getStrValues(keys);
        if (values == null) {
            LogUtil.debug("{} values empty!", this.getClass().getSimpleName());
            return Maps.newHashMap();
        }
        Map<String, List<TriggerItem>> itemListMap = new HashMap<>(values.size());
        String poolIdKey = Opt16.ofNullable(basicInvokeParam.poolIdKey()).orElse(ConstantsConfig.POOL_ID);
        int expectedRowCount = 0;
        for (int i = 0; i < keys.length; i++) {
            String str = values.get(i);
            if (Objects.nonNull(str)) {
                MatchDocs<SimpleDoc> temp = parseOneJimValue(str, type, keys[i], mergeSource(keys[i], i), null,
                        expectedRowCount);
                expectedRowCount = temp.size();
                int tempIdx = i;
                List<TriggerItem> items = temp.getData()
                    .stream()
                    .map(x -> convertTriggerItem(x, keys[tempIdx], poolIdKey, mergeSource(keys[tempIdx], tempIdx)))
                    .collect(Collectors.toList());
                itemListMap.put(keys[i], items);
            }
        }
        return itemListMap.entrySet()
            .stream()
            .collect(Collectors.toMap(Map.Entry::getKey, o -> MatchDocs.toMatchDocs(o.getValue().stream().map(t -> {
                SimpleDoc r = new SimpleDoc();
                r.setFieldValue(brTriggerItem, t);
                return r;
            }).collect(Collectors.toList()))));
    }

    @Override
    protected Opt16<MatchDocs<SimpleDoc>> responseProcess(Opt16<MatchDocs<SimpleDoc>> optData) {
        return super.responseProcess(optData);
    }

    protected TriggerItem convertTriggerItem(SimpleDoc doc, String jimKey, String poolIdKey,
            Map<String, Object> sourceValue) {

        return new TriggerItem().jimKey(jimKey)
            .triggerKey(null)
            .type(type)
            .poolId((String) Opt16.ofNullable(sourceValue).map(x -> x.get(poolIdKey)).orElse(null))
            .triggerScore(doc.getFieldValue(brTriggerScore))
            .timeStamp(Opt16.ofNullable(doc.<Long>getFieldValue(brTriggerTS)).orElse(0L))
            .source(sourceValue)
            .triggerType(basicInvokeParam.triggerType())
            .generalKeys(doc);
    }

}
