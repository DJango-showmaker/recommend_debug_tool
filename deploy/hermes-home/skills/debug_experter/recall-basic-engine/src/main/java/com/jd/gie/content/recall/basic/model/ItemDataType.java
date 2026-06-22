package com.jd.gie.content.recall.basic.model;

import lombok.Getter;

@Getter
public enum ItemDataType {

    LIVE_FEATURE("live_feature"), VIDEO_FEATURE("video_feature"), AUTHOR_FEATURE("content_rec_author_feature"),
    SKU_FEATURE("content_rec_sku_feature"), UNKOWN_FEATURE("unknown_feature"),;

    private final String type;

    ItemDataType(String type) {
        this.type = type;
    }

    public static ItemDataType getUserDataType(String type) {
        for (ItemDataType userDataType : ItemDataType.values()) {
            if (userDataType.type.equals(type)) {
                return userDataType;
            }
        }
        return null;
    }

}
