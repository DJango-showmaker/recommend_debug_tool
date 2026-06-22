package com.jd.gie.biz;

import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.core.model.base.FieldNameEnum;
import lombok.Getter;
import lombok.NonNull;
import lombok.Setter;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public enum BasicRecallFieldNameEnums implements FieldNameEnum {

    brTriggerItem(TriggerItem.class), brTriggerScore(Double.class), brMatchScore(Double.class), brTriggerTS(Long.class),
    brJimKey(String.class), brTriggerId(String.class), brPoolId(String.class), brBasicRecallItem(BasicRecallItem.class),
    brAppDebug(Map.class), brAuthorId(String.class), brItemId(String.class), brExpoTimeStamp(Long.class),
    brSubItemId(String.class), brValueScore(Double.class), brValueType(Integer.class), brSourceValue(Map.class),
    brId(String.class), brSimpleDoc(SimpleDoc.class), brDimension(String.class), brSkuType(String.class);

    private final int index;

    @Getter
    private String name;

    @Setter
    @Getter
    private FieldType fieldType;

    @Getter
    private Object defaultValue;

    @Getter
    @Setter
    private Class clazz;

    private static final Map<String, BasicRecallFieldNameEnums> BY_NAME_MAP = buildByNameMap();

    private static Map<String, BasicRecallFieldNameEnums> buildByNameMap() {
        Map<String, BasicRecallFieldNameEnums> map = new HashMap<>();
        for (BasicRecallFieldNameEnums e : values()) {
            map.put(e.name, e);
        }
        return Collections.unmodifiableMap(map);
    }

    public static BasicRecallFieldNameEnums getFieldName(String name) {
        return BY_NAME_MAP.get(name);
    }

    BasicRecallFieldNameEnums(@NonNull Class clazz) {
        initClassAndFieldType(clazz);
        this.name = name();
        this.index = ordinal();
    }

    BasicRecallFieldNameEnums(@NonNull Class clazz, String name, Object defaultValue, int index) {
        initClassAndFieldType(clazz);
        this.defaultValue = defaultValue;
        this.name = name;
        this.index = index;
    }

    BasicRecallFieldNameEnums(@NonNull Class clazz, String name, Object defaultValue) {
        initClassAndFieldType(clazz);
        this.defaultValue = defaultValue;
        this.name = name;
        this.index = ordinal();
    }

    BasicRecallFieldNameEnums(@NonNull Class clazz, Object defaultValue) {
        initClassAndFieldType(clazz);
        this.defaultValue = defaultValue;
        this.name = name();
        this.index = ordinal();
    }

    @Override
    public int getIndex() {
        return this.index;
    }

}