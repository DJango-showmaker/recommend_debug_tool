package com.jd.gie.content.recall.basic.operator.utils.vearch;

import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter
public enum BusinessEnum {

    INPUT("input"), OUTPUT("output"), MATERIAL_ID("materialId"), CONTENT_ID("contentId"), CONTENT("content"),
    CONTENT_TYPE("contentType"), VID("vid"), TITLE("title"), THUMBNAIL("thumbnail"), SOURCE("source"),
    SOURCE_LEVEL("sourceLevel"), VIDEO_URL("videoUrl"), IMAGE_URL("imageUrl"), PREDICT_PARAM("predictParam"),
    REQUEST("request"), FRAME_INFO("frameInfo"), VIDEO_FRAME_INFOS("videoFrameInfo"), OCR("ocr"),
    FACE_REQUEST("faceRequest"), FACE_RESPONSE("faceResponse"), FACE_LOG("faceLog"),
    FRAME_CREATE_TIME("frameCreateTime"), FRAME_URL("frameUrl"), FACE_VERSION("versionKey"), CID1("cid1"), CID2("cid2"),
    CID3("cid3"), VERSION("version"),

    // 本地模型
    RAW_BIZ_INPUT("rawBizInput"),

    // 流量相关
    // 流量标识
    TRAFFIC("traffic"),

    // 行为枚举
    SEND_LOG_TAG("sendLogTag"), CONTENT_RECORD("contentRecord"), CONTENT_RECORD_LIST("contentRecordList"),
    CONTENT_RECORD_LIST_STRING("contentRecordListString"), EMBEDDING("embedding"), ENTIRY("entity"),
    CREATE_TIME("createTime"), UPDATE_TIME("updateTime"),

    // 输出字段
    FEATURE_MAP("featureMap"), FEATURES("features"),;

    final private String code;

}
