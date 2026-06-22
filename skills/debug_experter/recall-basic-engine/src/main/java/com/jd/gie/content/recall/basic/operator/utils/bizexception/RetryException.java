package com.jd.gie.content.recall.basic.operator.utils.bizexception;

import lombok.Getter;

@Getter
public class RetryException extends BizException {

    private String msg;

    public RetryException(String errmsg) {
        super(errmsg);
        this.msg = errmsg;
    }

}
