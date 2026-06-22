package com.jd.gie.content.recall.basic.operator.processor.common;

import com.jd.fastjson.JSON;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.data.FilterOperationConfig;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.config.BlacklistDictManager;
import com.jd.gie.framework.common.util.spring.SpringUtils;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;
import static com.jd.gie.biz.BasicRecallFieldNameEnums.brTriggerItem;

@Slf4j
@Data
public class CommonFilterProcessor extends FlowProcessor {

    private static final int FILTER_DATA_TYPE_TRIGGER_ITEM = 1;

    private static final int FILTER_DATA_TYPE_RECALL_ITEM = 2;

    private FilterOperationConfig filterOperationConfig;

    private Integer filterDataType;

    private BlacklistDictManager blackDictManager;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    public void setBlacklistDictManagerForTest(BlacklistDictManager dictManager) {
        this.blackDictManager = dictManager;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig recallConfig) {
        super.doInitProcessorConfig(processorConfig, recallConfig);
        loadFilterConfig(processorConfig);
        return recallConfig;
    }

    private void loadFilterConfig(Map<String, Object> config) {
        if (config == null) {
            filterOperationConfig = null;
            filterDataType = null;
            return;
        }
        filterOperationConfig = JSON.parseObject(JSON.toJSONString(config.get("filterConfig")),
                FilterOperationConfig.class);
        Object filterDataTypeObj = config.get("filterDataType");
        if (filterDataTypeObj instanceof Number) {
            filterDataType = ((Number) filterDataTypeObj).intValue();
        }
        else if (filterDataTypeObj != null) {
            filterDataType = Integer.parseInt(filterDataTypeObj.toString());
        }
        else {
            filterDataType = null;
        }
    }

    protected boolean dataSetUp() {
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            vertex.getAnonymousDependency(i).getTarget().declareType(MaterialItems.class);
        }
        vertex.getAnonymousEmit(0).declareType(MaterialItems.class);
        return true;
    }

    @Override
    public int doProcess() {
        MaterialItems inputItems = getInputData();
        if (inputItems == null || inputItems.data() == null || inputItems.getOutputCount() == 0) {
            return emitOutputData(inputItems, 0, MaterialItems.class, 0);
        }

        if (filterOperationConfig == null || filterDataType == null) {
            return emitOutputData(inputItems, 0, MaterialItems.class, inputItems.getOutputCount());
        }

        Object filterValue = prepareFilterValue(resolveFilterValue());
        List<SimpleDoc> filteredDocs = new ArrayList<>(inputItems.getOutputCount());
        for (SimpleDoc doc : inputItems.data()) {
            if (passFilter(doc, filterValue)) {
                filteredDocs.add(doc);
            }
        }

        MaterialItems result = new MaterialItems(filteredDocs);
        LogUtil.info("CommonFilterProcessor filter result: before={}, after={}", inputItems.getOutputCount(),
                result.getOutputCount());
        return emitOutputData(result, 0, MaterialItems.class, result.getOutputCount());
    }

    private MaterialItems getInputData() {
        if (vertex.getAnonymousDependencySize() <= 0) {
            return null;
        }

        List<SimpleDoc> mergedDocs = new ArrayList<>();
        for (int i = 0; i < vertex.getAnonymousDependencySize(); i++) {
            MaterialItems items = getAnonymousInput(MaterialItems.class, i);
            if (items != null && items.data() != null) {
                mergedDocs.addAll(items.data());
            }
        }
        return new MaterialItems(mergedDocs);
    }

    private boolean passFilter(SimpleDoc doc, Object filterValue) {
        Object fieldValue = getFieldValueFromItem(doc);
        if (fieldValue == null) {
            return true;
        }
        return filterOperationConfig.getOperation().eval(fieldValue, filterValue);
    }

    private Object prepareFilterValue(Object filterValue) {
        if (filterValue == null || filterOperationConfig.getOperation() == null) {
            return filterValue;
        }
        switch (filterOperationConfig.getOperation()) {
            case IN:
            case NOT_IN:
                return prepareContainsValue(filterValue);
            default:
                return filterValue;
        }
    }

    private Object prepareContainsValue(Object filterValue) {
        if (filterValue instanceof Set<?>) {
            return filterValue;
        }
        if (filterValue instanceof Collection<?>) {
            return new HashSet<>((Collection<?>) filterValue);
        }
        if (filterValue instanceof String) {
            String[] parts = ((String) filterValue).split(",");
            Set<String> values = new HashSet<>(parts.length);
            for (String part : parts) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    values.add(trimmed);
                }
            }
            return values;
        }
        if (filterValue.getClass().isArray()) {
            int len = Array.getLength(filterValue);
            Set<Object> values = new HashSet<>(len);
            for (int i = 0; i < len; i++) {
                values.add(Array.get(filterValue, i));
            }
            return values;
        }
        Set<Object> values = new HashSet<>(1);
        values.add(filterValue);
        return values;
    }

    private Object resolveFilterValue() {
        Set<String> blacklistSet = resolveBlacklistSet();
        if (blacklistSet != null) {
            return blacklistSet;
        }

        return filterOperationConfig.getValue();
    }

    Set<String> resolveBlacklistSet() {
        String contextFilterKey = filterOperationConfig.getContextFilterKey();
        if (contextFilterKey == null || contextFilterKey.trim().isEmpty()) {
            return null;
        }
        BlacklistDictManager dictManager = getBlacklistDictManager();
        if (dictManager == null) {
            return null;
        }
        return dictManager.getBlacklist(contextFilterKey.trim());
    }

    private BlacklistDictManager getBlacklistDictManager() {
        if (blackDictManager != null) {
            return blackDictManager;
        }
        try {
            return SpringUtils.getBean(BlacklistDictManager.class);
        }
        catch (Exception e) {
            LogUtil.error("Failed to get BlacklistDictManager bean from spring context", e);
            return null;
        }
    }

    private Object getFieldValueFromItem(SimpleDoc doc) {
        String field = filterOperationConfig.getField();
        if (field == null) {
            return null;
        }

        if (filterDataType == FILTER_DATA_TYPE_TRIGGER_ITEM) {
            TriggerItem triggerItem = doc.getFieldValue(brTriggerItem);
            if (triggerItem == null) {
                return null;
            }
            return triggerItem.getFieldValue(field);
        }
        else if (filterDataType == FILTER_DATA_TYPE_RECALL_ITEM) {
            BasicRecallItem recallItem = doc.getFieldValue(brBasicRecallItem);
            if (recallItem == null) {
                return null;
            }
            return recallItem.getFieldValue(field);
        }
        return null;
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.CONTEXT;
    }

}
