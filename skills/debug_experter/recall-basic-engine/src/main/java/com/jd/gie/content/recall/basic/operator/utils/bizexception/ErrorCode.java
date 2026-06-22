package com.jd.gie.content.recall.basic.operator.utils.bizexception;

import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter
public enum ErrorCode {

    SUCCESS(0, "成功"), INTERNAL_ERROR(100, "内部错误"), UNKONWN_ERROR(101, "未知错误"), DEAL_MSG_ERROR(102, "消费消息失败"),
    INTERNAL_SOME_CODE_ERROR(103, "部分错误"), INTERNAL_DEGADE_CODE_ERROR(104, "降级错误"),
    LACK_SOME_MODEL_RESULT(105, "缺失部分模型结果"), SYSTEM_BUSY(106, "系统繁忙, 请稍后重试"), EXTERNAL_TIMEOUT(107, "外部服务超时"),
    MESSAGE_TIMEOUT(108, "消息已超时"), MESSAGE_SKIP(109, "跳过消息"), CALCULATE_EMB_ERROR(110, "计算错误"),
    SEARCH_EMB_ERROR(111, "搜索向量错误"), CONFIG_ERROR(112, "配置错误"), MODEL_OFFLINE(113, "模型离线"),

    // 外部错误
    EXTERNAL_ERROR(300, "外部错误"), CALL_MODEL_ERROR(301, "调用模型失败"), SNED_MQ_ERROE(302, "发送mq失败"),

    PARAM_ERROR(400, "参数错误"),

    ;

    private Integer code;

    private String msg;

    public boolean success() {
        if (this == SUCCESS || this == MESSAGE_SKIP) {
            return true;
        }
        return false;
    }

}
