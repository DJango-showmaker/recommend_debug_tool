package com.jd.gie.content.recall.basic.model;

import lombok.Getter;

@Getter
public enum UserDataType {

    // uads user data type
    USER_BEHAVIOR("user_behavior_info"), USER_LABEL("user_label_info"), USER_FEATURE("user_feature_info"),
    CONTENT_REC_USER_FEATURE("content_rec_user_feature_info"),
    CONTENT_REC_USER_SEQ_FEATURE("content_rec_user_seq_feature_info"),
    HLDS_USER_BEHAVIOR_FEATURE("hlds_user_behavior_info"), NON_POLAR_USER_FEATURE("non_polar_user_feature_info"),
    UNKOWN_FEATURE("unknown_feature"),;

    private final String type;

    UserDataType(String type) {
        this.type = type;
    }

    public static UserDataType getUserDataType(String type) {
        for (UserDataType userDataType : UserDataType.values()) {
            if (userDataType.type.equals(type)) {
                return userDataType;
            }
        }
        return null;
    }

}
