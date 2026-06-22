package com.jd.gie.content.recall.basic.operator.third;

import com.alibaba.fastjson2.JSON;
import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.framework.common.config.enums.Type;
import lombok.Data;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.io.Serializable;
import java.util.Map;

@Data
@Accessors(fluent = true)
@Slf4j
public class TriggerItem implements Serializable, Comparable<TriggerItem> {

    private static final long serialVersionUID = 1L;

    private String jimKey;

    private String triggerKey;

    private String poolId;

    private TriggerType triggerType;

    private Type type;

    private Double triggerScore;

    private String triggerName;

    private long timeStamp;

    private Map<String, Object> source;

    private SimpleDoc generalKeys;

    @Override
    public int compareTo(@NotNull TriggerItem o) {
        if (this.triggerScore == null) {
            return 1;
        }
        if (o.triggerScore() == null) {
            return -1;
        }
        return Double.compare(this.triggerScore, o.triggerScore);
    }

    public String toString() {
        return JSON.toJSONString(this);
    }

    public SimpleDoc convertToSimpleDoc() {
        SimpleDoc doc = new SimpleDoc();

        doc.setFieldValue("jimKey", this.jimKey);
        doc.setFieldValue("triggerKey", this.triggerKey);
        doc.setFieldValue(BasicRecallFieldNameEnums.brTriggerId, this.triggerKey);
        doc.setFieldValue("poolId", this.poolId);
        doc.setFieldValue("triggerType", this.triggerType);
        doc.setFieldValue("type", this.type);
        doc.setFieldValue("triggerScore", this.triggerScore);
        doc.setFieldValue("triggerName", this.triggerName);
        doc.setFieldValue("timeStamp", this.timeStamp);

        doc.setFieldValue("source", this.source);
        doc.setFieldValue("generalKeys", this.generalKeys);

        return doc;
    }

    public Object getFieldValue(String field) {
        if (field == null) {
            return null;
        }
        switch (field) {
            case "jimKey":
                return this.jimKey;
            case "triggerKey":
                return this.triggerKey;
            case "poolId":
                return this.poolId;
            case "triggerType":
                return this.triggerType;
            case "type":
                return this.type;
            case "triggerScore":
                return this.triggerScore;
            case "triggerName":
                return this.triggerName;
            case "timeStamp":
                return this.timeStamp;
            default:
                return this.source != null ? this.source.get(field) : null;
        }
    }

    public void setFieldValue(String field, Object value) {
        if (field == null) {
            return;
        }
        switch (field) {
            case "jimKey":
                this.jimKey = (String) value;
                break;
            case "triggerKey":
                this.triggerKey = (String) value;
                break;
            case "poolId":
                this.poolId = (String) value;
                break;
            case "triggerType":
                this.triggerType = (TriggerType) value;
                break;
            case "type":
                this.type = (Type) value;
                break;
            case "triggerScore":
                this.triggerScore = (Double) value;
                break;
            case "triggerName":
                this.triggerName = (String) value;
                break;
            case "timeStamp":
                this.timeStamp = value != null ? (Long) value : 0L;
                break;
            default:
                if (this.source == null) {
                    this.source = new java.util.HashMap<>();
                }
                this.source.put(field, value);
                break;
        }
    }

}