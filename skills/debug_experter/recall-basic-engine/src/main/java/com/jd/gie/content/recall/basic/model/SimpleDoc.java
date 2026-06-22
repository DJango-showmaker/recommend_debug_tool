package com.jd.gie.content.recall.basic.model;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.model.data.JimDBValuePatternFormat;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.content.recall.basic.operator.utils.StrUtils;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.core.model.ds.Row;
import lombok.Data;
import lombok.Getter;
import lombok.NonNull;
import lombok.ToString;

import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.*;

@Getter
@ToString
public class SimpleDoc {

    private final Map<BasicRecallFieldNameEnums, Object> innerData;

    private Map<String, Object> extData;

    @SuppressWarnings("unchecked")
    public SimpleDoc(Map<BasicRecallFieldNameEnums, Object> data) {
        if (data instanceof EnumMap) {
            innerData = data;
        }
        else {
            innerData = new EnumMap<>(BasicRecallFieldNameEnums.class);
            innerData.putAll(data);
        }
        extData = null;
    }

    public SimpleDoc() {
        innerData = new EnumMap<>(BasicRecallFieldNameEnums.class);
        extData = null;
    }

    public SimpleDoc(BasicRecallFieldNameEnums field, Object value) {
        innerData = Collections.singletonMap(field, value);
        extData = Collections.emptyMap();
    }

    public SimpleDoc putExtData(String key, @NonNull Object value) {
        ensureExtData().put(key, value);
        return this;
    }

    public void putExtData(Map<String, Object> extData) {
        if (extData != null) {
            ensureExtData().putAll(extData);
        }
    }

    private Map<String, Object> ensureExtData() {
        if (extData == null) {
            extData = new HashMap<>(8);
        }
        return extData;
    }

    public String getId() {
        return this.getFieldValue(brId);
    }

    public SimpleDoc setId(String id) {
        return this.setFieldValue(brId, id);
    }

    public Double getScore() {
        return this.getFieldValue(brMatchScore);
    }

    public SimpleDoc setTriggerScore(Double score) {
        return this.setFieldValue(brTriggerScore, score);
    }

    public SimpleDoc setScore(Double score) {
        return this.setFieldValue(brMatchScore, score);
    }

    public SimpleDoc setType(Integer type) {
        return this.setFieldValue(brValueType, type);
    }

    public Integer getType() {
        return this.getFieldValue(brValueType);
    }

    public String getTriggerId() {
        return this.getFieldValue(brTriggerId);
    }

    public SimpleDoc setTriggerId(String triggerId) {
        return this.setFieldValue(brTriggerId, triggerId);
    }

    public SimpleDoc addExtData(String key, Object v) {
        ensureExtData().put(key, v);
        return this;
    }

    public <T> T getFieldValue(BasicRecallFieldNameEnums fieldName) {
        return (T) ObjectUtil.defaultIfNull(this.innerData.get(fieldName), (fieldN) -> fieldName.getDefaultValue());
    }

    public <T> T getFieldValue(BasicRecallFieldNameEnums fieldName, T defaultValue) {
        return (T) ObjectUtil.defaultIfNull(this.innerData.get(fieldName), defaultValue);
    }

    public <T> T getFieldValue(BasicRecallFieldNameEnums fieldName, Supplier<T> defaultValue) {
        return (T) ObjectUtil.defaultIfNull(this.innerData.get(fieldName), defaultValue.get());
    }

    public <T> T getFieldValue(@NonNull String fieldName) {
        BasicRecallFieldNameEnums fieldNameEnum = BasicRecallFieldNameEnums.getFieldName(fieldName);
        if (fieldNameEnum == null) {
            return (T) extData.get(fieldName);
        }
        return this.getFieldValue(fieldNameEnum);
    }

    public <T> T getFieldValue(@NonNull String fieldName, T defaultValue) {
        return ObjectUtil.defaultIfNull(this.getFieldValue(fieldName), defaultValue);
    }

    public <T> T getFieldValue(@NonNull String fieldName, Supplier<T> defaultValue) {
        return ObjectUtil.defaultIfNull(this.getFieldValue(fieldName), defaultValue.get());
    }

    public <T> T computeIfAbsent(BasicRecallFieldNameEnums fieldName,
            Function<BasicRecallFieldNameEnums, T> mappingFunction) {
        return (T) this.innerData.computeIfAbsent(fieldName, mappingFunction);
    }

    public void removeKey(@NonNull String fieldNameStr) {
        BasicRecallFieldNameEnums fieldName = BasicRecallFieldNameEnums.getFieldName(fieldNameStr);
        if (fieldName != null) {
            this.removeKey(fieldName);
        }
        else {
            extData.remove(fieldNameStr);
        }
    }

    public void removeKey(BasicRecallFieldNameEnums fieldName) {
        this.innerData.remove(fieldName);
    }

    public SimpleDoc setFieldValue(String fieldName, Object value) {
        if (value == null) {
            return this;
        }
        BasicRecallFieldNameEnums fieldNameEnum = BasicRecallFieldNameEnums.getFieldName(fieldName);
        if (fieldNameEnum == null) {
            ensureExtData().put(fieldName, value);
            return this;
        }
        this.innerData.put(fieldNameEnum, fieldNameEnum.transfer(value));
        return this;
    }

    public SimpleDoc setFieldValue(@NonNull BasicRecallFieldNameEnums fieldNameEnum, Object value) {
        if (value != null) {
            this.innerData.put(fieldNameEnum, fieldNameEnum.transfer(value));
        }
        return this;
    }

    public static SimpleDoc convertFromRow(Row row) {
        SimpleDoc tempDoc = row.getFieldValue(brSimpleDoc);
        if (tempDoc != null) {
            return tempDoc;
        }
        Map<String, Object> extData = row.getExtData();
        SimpleDoc localDoc = new SimpleDoc();
        if (extData != null) {
            localDoc.putExtData(extData);
        }
        row.data().forEach((k, v) -> {
            BasicRecallFieldNameEnums fieldNameEnum = BasicRecallFieldNameEnums.getFieldName(k.getName());
            if (fieldNameEnum != null) {
                localDoc.setFieldValue(fieldNameEnum, v);
            }
        });
        return localDoc;
    }

    public Map<String, Object> mergeData() {
        if (this.innerData == null) {
            return extData;
        }
        Map<String, Object> temp = new HashMap<>(innerData.size() + (extData != null ? extData.size() : 0));
        for (Map.Entry<BasicRecallFieldNameEnums, Object> entry : innerData.entrySet()) {
            temp.put(entry.getKey().getName(), entry.getValue());
        }
        if (extData != null) {
            temp.putAll(extData);
        }
        return temp;
    }

    public Map<BasicRecallFieldNameEnums, Object> data() {
        return innerData;
    }

    public Set<Object> dataAllKeys() {
        Set<Object> result = new HashSet<>(innerData.size() + (extData != null ? extData.size() : 0));
        result.addAll(innerData.keySet());
        if (extData != null) {
            result.addAll(extData.keySet());
        }
        return result;
    }

    public static SimpleDoc fromRow(Row r) {
        SimpleDoc doc = new SimpleDoc();
        for (Map.Entry<FieldNameEnum, Object> entry : r.data().entrySet()) {
            if (entry.getKey() instanceof BasicRecallFieldNameEnums) {
                doc.innerData.put((BasicRecallFieldNameEnums) entry.getKey(), entry.getValue());
            }
        }
        doc.putExtData(r.getExtData());
        return doc;
    }

    public static Row toRow(SimpleDoc doc) {
        Row r = new Row();
        r.setFieldValue(brSimpleDoc, doc);
        return r;
    }

    public static SimpleDoc fromGeneralStr(String str, JimDBValuePatternFormat format,
            boolean ignoreFormatMissingValue) {
        try {
            SimpleDoc r = new SimpleDoc();
            String fieldStr;

            if (format.getIdSep() != null && format.getIdName() != null) {
                LogUtil.warn("format wrong, no need id format config idName:{}, idSep:{}", format.getIdName(),
                        format.getIdSep());
                return r;
            }
            else {
                fieldStr = str;
            }
            List<String> fieldValues = StrUtils.splitByStr(fieldStr, format.getFieldSep());
            if (fieldValues.size() < format.getFieldColumns().size()) {
                if (!ignoreFormatMissingValue) {
                    LogUtil.warn("fieldValues:{} format wrong, fieldSep:{}, require fields:{}", fieldStr,
                            format.getFieldSep(), format.getFieldColumns());
                    return null;
                }
                else {
                    LogUtil.warn("fieldValues:{} format wrong, continue, fieldSep:{}, require fields:{}", fieldValues,
                            format.getFieldSep(), format.getFieldColumns());
                }
            }
            int fieldCount = Math.min(fieldValues.size(), format.getFieldColumns().size());
            for (int i = 0; i < fieldCount; i++) {
                String column = format.getFieldColumns().get(i);
                String value = fieldValues.get(i);

                // 优化GC: 延迟 trim，只有存在前后空白时才调用
                if (value != null && !value.isEmpty()) {
                    char first = value.charAt(0);
                    char last = value.charAt(value.length() - 1);
                    if (first <= ' ' || last <= ' ') {
                        value = value.trim();
                    }
                }

                BasicRecallFieldNameEnums fieldType = BasicRecallFieldNameEnums.getFieldName(column);
                if (fieldType != null && fieldType.getFieldType() == FieldType.ARRAY) {
                    if (value != null) {
                        String[] arr = value.split("\u001d");
                        r.setFieldValue(column, arr);
                    }
                    else {
                        r.setFieldValue(column, fieldType.getDefaultValue());
                    }
                }
                else {
                    r.setFieldValue(column, value);
                }
            }
            return r;
        }
        catch (Exception e) {
            LogUtil.warn("parse str error, {}, {}", str, e);
            return null;
        }
    }

    public static List<SimpleDoc> fromGeneralStrMultiRow(String str, JimDBValuePatternFormat format,
            boolean ignoreFormatMissingValue) {
        try {
            if (format.getRowSep() == null) {
                return Collections.singletonList(fromGeneralStr(str, format, ignoreFormatMissingValue));
            }
            List<String> rows = StrUtil.split(str, format.getRowSep(), true, true);
            // 优化GC: 用for循环替代stream.map.collect
            List<SimpleDoc> result = new ArrayList<>(rows.size());
            for (String row : rows) {
                SimpleDoc doc = fromGeneralStr(row, format, ignoreFormatMissingValue);
                if (doc != null) {
                    result.add(doc);
                }
            }
            return result;
        }
        catch (Exception e) {
            LogUtil.warn("parse str error, {}, {}", str, e);
            return null;
        }
    }

}