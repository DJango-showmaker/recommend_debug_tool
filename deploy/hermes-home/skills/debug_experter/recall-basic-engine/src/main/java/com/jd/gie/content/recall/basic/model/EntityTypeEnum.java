//
// Source code recreated from a .class file by IntelliJ IDEA
// (powered by FernFlower decompiler)
//

package com.jd.gie.content.recall.basic.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public enum EntityTypeEnum {

    IMAGE_TEXT("imageText", "100", "图文类型"), LIVE("live", "200", "直播类型"), VIDEO("video", "300", "视频类型"),
    NEW_RELEASE("newRelease", "400", "店铺上新集合类型"), SHOP("shop", "500", "店铺类型"), TOPIC("topic", "600", "话题类型"),
    AUTHOR("author", "700", "创作者（达人、主播）类型"), VIDEO_IP("videoIP", "301", "影视综IP类型"),
    CONTENT("content", "900", "内容类型（包含图文、视频）"), SKU("sku", "1000", "商品"), CIRCLE("circle", "800", "圈子类型"),
    SKU_LIST("skuList", "1100", "商品列表类型");

    private final String type;

    private final String id;

    private final String note;

    private static final Map<String, EntityTypeEnum> ID_LOOKUP_MAP;

    private EntityTypeEnum(String type, String id, String note) {
        this.type = type;
        this.id = id;
        this.note = note;
    }

    public static EntityTypeEnum fromId(String id) {
        EntityTypeEnum result = (EntityTypeEnum) ID_LOOKUP_MAP.get(id);
        if (result == null) {
            throw new IllegalArgumentException("无效的类型ID: " + id);
        }
        else {
            return result;
        }
    }

    public String toString() {
        return this.name();
    }

    public String getType() {
        return this.type;
    }

    public String getId() {
        return this.id;
    }

    public String getNote() {
        return this.note;
    }

    static {
        Map<String, EntityTypeEnum> map = new LinkedHashMap();
        EntityTypeEnum[] var1 = values();
        int var2 = var1.length;

        for (int var3 = 0; var3 < var2; ++var3) {
            EntityTypeEnum type = var1[var3];
            if (map.containsKey(type.id)) {
                throw new IllegalStateException("重复的枚举ID: " + type.id);
            }

            map.put(type.id, type);
        }

        ID_LOOKUP_MAP = Collections.unmodifiableMap(map);
    }

}