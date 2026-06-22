package com.jd.gie.content.recall.basic.operator.third;

import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.api.IExposureFilter;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.RecallExposureConfig;
import lombok.Data;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Data
@Accessors(fluent = true)
@Slf4j
public class BasicRecallItem
        implements Comparable<BasicRecallItem>, Serializable, IExposureFilter<BasicRecallItem, CommonRecallConfig> {

    private static final long serialVersionUID = 1L;

    private String jimKey;

    private String recallItemKey;

    private String recallItemId;

    private String subItemId;

    private String authorId;

    private String status;

    private String poolId;

    private Double matchScore;

    private Double valueScore;

    private Double rankScore;

    private TriggerItem triggerItem;

    private BasicRecallItem sourceItem;

    private Integer type;

    private Integer matchPriority;

    private String matchName;

    private List<String> matchNameList;

    private List<String> keyList;

    private Map<String, Object> extData;

    private Map<String, Object> ensureExtData() {
        if (extData == null) {
            extData = new ConcurrentHashMap<>(4);
        }
        return extData;
    }

    public Map<String, Object> extData() {
        return ensureExtData();
    }

    @Override
    public int compareTo(@NotNull BasicRecallItem o) {
        if (this.matchScore == null) {
            return 1;
        }
        if (o.matchScore == null) {
            return -1;
        }
        return Double.compare(this.matchScore, o.matchScore);
    }

    public boolean skipFilter(CommonRecallConfig config) {
        if (config == null || config.getRecallExposureConfig() == null) {
            return false;
        }

        RecallExposureConfig exposureConfig = config.getRecallExposureConfig();
        String fieldName = exposureConfig.getFilterConditionFieldName();
        if (fieldName == null || fieldName.trim().isEmpty()) {
            return false;
        }

        Object fieldValue = getFieldValue(fieldName);
        Object conditionValue = exposureConfig.getFilterConditionFieldValue();

        return exposureConfig.getCompareOperation().eval(fieldValue, conditionValue);
    }

    @SuppressWarnings("unchecked")
    public <T> T getFieldValue(BasicRecallFieldNameEnums field) {
        return (T) getFieldValue(field.getName());
    }

    public Object getFieldValue(String fieldName) {
        if (fieldName == null || fieldName.trim().isEmpty()) {
            return null;
        }

        switch (fieldName) {
            case "jimKey":
                return this.jimKey;
            case "recallItemKey":
                return this.recallItemKey;
            case "recallItemId":
                return this.recallItemId;
            case "subItemId":
                return this.subItemId;
            case "authorId":
                return this.authorId;
            case "status":
                return this.status;
            case "poolId":
                return this.poolId;
            case "matchScore":
                return this.matchScore;
            case "valueScore":
                return this.valueScore;
            case "rankScore":
                return this.rankScore;
            case "type":
                return this.type;
            case "matchPriority":
                return this.matchPriority;
            case "matchName":
                return this.matchName;
            default:
                return extData != null ? extData.get(fieldName) : null;
        }
    }

    public void setFieldValue(BasicRecallFieldNameEnums fieldName, Object value) {
        if (fieldName == null) {
            return;
        }
        setFieldValue(fieldName.getName(), value);
    }

    @SuppressWarnings("unchecked")
    public void setFieldValue(String fieldName, Object value) {
        if (fieldName == null || fieldName.trim().isEmpty()) {
            return;
        }

        switch (fieldName) {
            case "jimKey":
                this.jimKey = value != null ? value.toString() : null;
                break;
            case "recallItemKey":
                this.recallItemKey = value != null ? value.toString() : null;
                break;
            case "recallItemId":
                this.recallItemId = value != null ? value.toString() : null;
                break;
            case "subItemId":
                this.subItemId = value != null ? value.toString() : null;
                break;
            case "authorId":
                this.authorId = value != null ? value.toString() : null;
                break;
            case "status":
                this.status = value != null ? value.toString() : null;
                break;
            case "poolId":
                this.poolId = value != null ? value.toString() : null;
                break;
            case "matchScore":
                this.matchScore = value instanceof Number ? ((Number) value).doubleValue() : null;
                break;
            case "valueScore":
                this.valueScore = value instanceof Number ? ((Number) value).doubleValue() : null;
                break;
            case "rankScore":
                this.rankScore = value instanceof Number ? ((Number) value).doubleValue() : null;
                break;
            case "type":
                this.type = value instanceof Number ? ((Number) value).intValue() : null;
                break;
            case "matchPriority":
                this.matchPriority = value instanceof Number ? ((Number) value).intValue() : null;
                break;
            case "matchName":
                this.matchName = value != null ? value.toString() : null;
                break;
            case "matchNameList":
                this.matchNameList = (List<String>) value;
                break;
            case "keyList":
                this.keyList = (List<String>) value;
                break;
            default:
                if (value != null) {
                    ensureExtData().put(fieldName, value);
                }
                break;
        }
    }

    public SimpleDoc convertToSimpleDoc() {
        SimpleDoc doc = new SimpleDoc();
        doc.setId(this.recallItemId);
        doc.setScore(this.matchScore);
        doc.setType(this.type);

        doc.setFieldValue("triggerItem", this.triggerItem);
        doc.setFieldValue("sourceItem", this.sourceItem);
        doc.setFieldValue("jimKey", this.jimKey);
        doc.setFieldValue("recallItemKey", this.recallItemKey);
        doc.setFieldValue("recallItemId", this.recallItemId);
        doc.setFieldValue("subItemId", this.subItemId);
        doc.setFieldValue("authorId", this.authorId);
        doc.setFieldValue("status", this.status);
        doc.setFieldValue("poolId", this.poolId);
        doc.setFieldValue("matchScore", this.matchScore);
        doc.setFieldValue("valueScore", this.valueScore);
        doc.setFieldValue("rankScore", this.rankScore);
        doc.setFieldValue("matchPriority", this.matchPriority);
        doc.setFieldValue("matchName", this.matchName);
        doc.setFieldValue("matchNameList", this.matchNameList);
        doc.setFieldValue("keyList", this.keyList);

        if (extData != null) {
            extData.forEach(doc::setFieldValue);
        }
        return doc;
    }

    /**
     * 严格获取字段值结果封装
     */
    @Data
    @Accessors(fluent = true)
    public static class FieldResult {

        private boolean exists;

        private Object value;

        public static FieldResult found(Object value) {
            FieldResult result = new FieldResult();
            result.exists = true;
            result.value = value;
            return result;
        }

        public static FieldResult notFound() {
            FieldResult result = new FieldResult();
            result.exists = false;
            return result;
        }

    }

    /**
     * 严格获取字段值
     * @param fieldName 字段名
     * @return FieldResult 包含是否存在和值
     */
    public FieldResult getFieldValueStrict(String fieldName) {
        if (fieldName == null || fieldName.trim().isEmpty()) {
            return FieldResult.notFound();
        }

        switch (fieldName) {
            case "jimKey":
                return FieldResult.found(this.jimKey);
            case "recallItemKey":
                return FieldResult.found(this.recallItemKey);
            case "recallItemId":
                return FieldResult.found(this.recallItemId);
            case "subItemId":
                return FieldResult.found(this.subItemId);
            case "authorId":
                return FieldResult.found(this.authorId);
            case "status":
                return FieldResult.found(this.status);
            case "poolId":
                return FieldResult.found(this.poolId);
            case "matchScore":
                return FieldResult.found(this.matchScore);
            case "valueScore":
                return FieldResult.found(this.valueScore);
            case "rankScore":
                return FieldResult.found(this.rankScore);
            case "type":
                return FieldResult.found(this.type);
            case "matchPriority":
                return FieldResult.found(this.matchPriority);
            case "matchName":
                return FieldResult.found(this.matchName);
            default:
                if (extData != null && extData.containsKey(fieldName)) {
                    return FieldResult.found(extData.get(fieldName));
                }
                return FieldResult.notFound();
        }
    }

}