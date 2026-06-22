package com.jd.gie.biz.uads;

import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.core.model.common.v2.annotation.Alias;
import lombok.Getter;
import lombok.NonNull;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.util.List;

@Getter
@Accessors(chain = true)
@Alias(value = "ContentRecUserFeatureInfo", levelOne = 108)
public enum BizUserFeatures implements FieldNameEnum {

    user_search_sku_list_180day(List.class, 1622),;

    private final int index;

    @Setter
    private FieldType fieldType;

    @Getter
    private final String name;

    @Setter
    private Class clazz;

    private Object defaultValue;

    BizUserFeatures(@NonNull Class clazz) {
        initClassAndFieldType(clazz);
        this.index = ordinal();
        this.name = name();
    }

    BizUserFeatures(@NonNull Class clazz, int index) {
        initClassAndFieldType(clazz);
        this.index = index;
        this.name = name();
    }

    BizUserFeatures(@NonNull Class clazz, Object defaultValue) {
        initClassAndFieldType(clazz);
        this.defaultValue = defaultValue;
        this.index = ordinal();
        this.name = name();
    }

}