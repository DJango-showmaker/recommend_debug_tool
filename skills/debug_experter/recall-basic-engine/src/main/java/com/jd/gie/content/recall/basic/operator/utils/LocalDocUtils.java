package com.jd.gie.content.recall.basic.operator.utils;

import com.google.common.base.Splitter;
import com.google.common.base.Strings;
import com.jd.gie.biz.BasicRecallFieldNameEnums;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.MatchDocs;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Slf4j
public class LocalDocUtils {

    public static Object getDocProperty(SimpleDoc item, String fieldName) {
        if (Strings.isNullOrEmpty(fieldName)) {
            return null;
        }
        List<String> fieldList = new ArrayList<>(Splitter.on(".").limit(2).splitToList(fieldName));
        if (fieldList.isEmpty()) {
            return null;
        }
        BasicRecallFieldNameEnums fieldNameEnum;
        if (fieldList.size() == 1) {
            Object objectValue = item.getFieldValue(fieldName);
            if (objectValue != null) {
                return objectValue;
            }
        }
        String firstField = fieldList.get(0);
        fieldNameEnum = BasicRecallFieldNameEnums.getFieldName(firstField);
        if (Objects.isNull(fieldNameEnum)) {
            return null;
        }
        if (fieldNameEnum.getClazz() == MatchDocs.class) {
            MatchDocs<SimpleDoc> subDocs = item.getFieldValue(fieldNameEnum);
            if (subDocs != null && subDocs.getData().size() == 1) {
                SimpleDoc subDoc = subDocs.getData().get(0);
                return getDocProperty(subDoc, fieldList.get(1));
            }
        }
        return null;
    }

}
