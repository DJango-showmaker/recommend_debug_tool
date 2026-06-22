package com.jd.gie.content.recall.basic.operator.utils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.jd.gie.content.recall.basic.model.EntityTypeEnum;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
public enum OutputValueFormat {

    COMMA_JOIN {
        @Override
        public String convert(Object value, String param) {
            if (value == null) {
                return null;
            }
            if (value instanceof Collection) {
                return ((Collection<?>) value).stream().map(String::valueOf).collect(Collectors.joining(","));
            }
            if (value.getClass().isArray()) {
                int length = Array.getLength(value);
                List<String> elements = new ArrayList<>(length);
                for (int i = 0; i < length; i++) {
                    elements.add(String.valueOf(Array.get(value, i)));
                }
                return String.join(",", elements);
            }
            return value.toString();
        }
    },
    JSON {
        @Override
        public String convert(Object value, String param) throws JsonProcessingException {
            if (value == null) {
                return null;
            }
            return ObjectMapperUtils.mapper.writeValueAsString(value);
        }
    },
    ENUM {
        @Override
        public String convert(Object value, String enumTypeName) {
            if (value == null) {
                return null;
            }
            if (enumTypeName == null) {
                log.warn("ENUM format requires enumTypeName parameter");
                return String.valueOf(value);
            }

            try {
                // 根据枚举类型名称使用 switch case 进行转换
                switch (enumTypeName) {
                    case "EntityTypeEnum":
                    case "com.jd.gie.content.recall.basic.model.EntityTypeEnum":
                        EntityTypeEnum type = EntityTypeEnum.fromId(String.valueOf(value));
                        return type.name();
                    default:
                        log.warn("Unsupported enum type: {}", enumTypeName);
                        return String.valueOf(value);
                }
            }
            catch (Exception e) {
                log.warn("Failed to convert value {} using enum type {}: {}", value, enumTypeName, e.getMessage());
                return String.valueOf(value);
            }
        }
    };

    /**
     * 转换值
     * @param value 待转换的值
     * @param param 转换参数，对于 ENUM 类型是枚举类型名称，其他类型可忽略
     * @return 转换后的字符串
     */
    public abstract String convert(Object value, String param) throws JsonProcessingException;

    public static OutputValueFormat from(String name) {
        if (name == null) {
            return null;
        }
        try {
            return OutputValueFormat.valueOf(name.trim().toUpperCase());
        }
        catch (IllegalArgumentException ex) {
            return null;
        }
    }

}