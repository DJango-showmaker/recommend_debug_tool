package com.jd.gie.content.recall.basic.operator.utils.bizexception;

import lombok.Getter;

@Getter
public class BizException extends RuntimeException {

    private ErrorCode errorCode;

    private final String errMsg;

    public BizException(String errmsg1) {
        super(errmsg1);
        this.errMsg = errmsg1;
    }

    public BizException(ErrorCode errorCode) {
        super(errorCode.getMsg());
        this.errorCode = errorCode;
        this.errMsg = errorCode.getMsg();
    }

}
