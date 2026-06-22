package com.jd.gie.content.recall.basic.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public enum RecallType {

    /**
     * KV召回类型 - Key-Value存储召回
     */
    KV("kv", "100", "KV召回"),

    /**
     * KKV召回类型 - Key-Key-Value存储召回
     */
    KKV("kkv", "200", "KKV召回"),

    /**
     * INDEX召回类型 - 索引召回（如ES索引）
     */
    INDEX("index", "300", "索引召回"),

    /**
     * EMB召回类型 - 向量嵌入召回
     */
    EMB("emb", "400", "向量召回"),

    FETCH_ATTR("fetch_attr", "500", "补齐正排"),

    UNKNOWN("unknown", "0", "未知");

    private final String type;

    private final String code;

    private final String description;

    private static final Map<String, RecallType> CODE_LOOKUP_MAP;

    private static final Map<String, RecallType> TYPE_LOOKUP_MAP;

    RecallType(String type, String code, String description) {
        this.type = type;
        this.code = code;
        this.description = description;
    }

    /**
     * 根据编码获取召回类型
     * @param code 编码
     * @return RecallType枚举值
     * @throws IllegalArgumentException 如果编码不存在
     */
    public static RecallType fromCode(String code) {
        RecallType result = CODE_LOOKUP_MAP.get(code);
        if (result == null) {
            throw new IllegalArgumentException("无效的召回类型编码: " + code);
        }
        return result;
    }

    /**
     * 根据类型名称获取召回类型
     * @param type 类型名称
     * @return RecallType枚举值
     */
    public static RecallType fromType(String type) {
        return TYPE_LOOKUP_MAP.get(type);
    }

    /**
     * 安全地根据编码获取召回类型，不存在时返回null
     * @param code 编码
     * @return RecallType枚举值或null
     */
    public static RecallType safeFromCode(String code) {
        return CODE_LOOKUP_MAP.get(code);
    }

    /**
     * 安全地根据类型名称获取召回类型，不存在时返回null
     * @param type 类型名称
     * @return RecallType枚举值或null
     */
    public static RecallType safeFromType(String type) {
        return TYPE_LOOKUP_MAP.get(type);
    }

    /**
     * 检查给定编码是否有效
     * @param code 编码
     * @return 是否有效
     */
    public static boolean isValidCode(String code) {
        return CODE_LOOKUP_MAP.containsKey(code);
    }

    /**
     * 检查给定类型名称是否有效
     * @param type 类型名称
     * @return 是否有效
     */
    public static boolean isValidType(String type) {
        return TYPE_LOOKUP_MAP.containsKey(type);
    }

    /**
     * 获取所有有效的召回类型编码
     * @return 编码数组
     */
    public static String[] getAllCodes() {
        return CODE_LOOKUP_MAP.keySet().toArray(new String[0]);
    }

    /**
     * 获取所有有效的召回类型名称
     * @return 类型名称数组
     */
    public static String[] getAllTypes() {
        return TYPE_LOOKUP_MAP.keySet().toArray(new String[0]);
    }

    @Override
    public String toString() {
        return this.name();
    }

    public String getType() {
        return this.type;
    }

    public String getCode() {
        return this.code;
    }

    public String getDescription() {
        return this.description;
    }

    static {
        Map<String, RecallType> codeMap = new LinkedHashMap<>();
        Map<String, RecallType> typeMap = new LinkedHashMap<>();

        RecallType[] values = values();
        for (RecallType recallType : values) {
            // 检查编码重复
            if (codeMap.containsKey(recallType.code)) {
                throw new IllegalStateException("重复的召回类型编码: " + recallType.code);
            }
            codeMap.put(recallType.code, recallType);

            // 检查类型名称重复
            if (typeMap.containsKey(recallType.type)) {
                throw new IllegalStateException("重复的召回类型名称: " + recallType.type);
            }
            typeMap.put(recallType.type, recallType);
        }

        CODE_LOOKUP_MAP = Collections.unmodifiableMap(codeMap);
        TYPE_LOOKUP_MAP = Collections.unmodifiableMap(typeMap);
    }

}
