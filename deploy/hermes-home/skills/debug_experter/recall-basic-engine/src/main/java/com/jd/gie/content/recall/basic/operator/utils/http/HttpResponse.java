package com.jd.gie.content.recall.basic.operator.utils.http;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Objects;

@Getter
@AllArgsConstructor
public class HttpResponse {

    public static final int HttpStatus_DEGRADE = 104;

    public static final int HttpStatus_TIMEOUT = 499;

    private final int statusCode;

    private final String body;

    public boolean isSuccessful() {
        return statusCode >= 200 && statusCode < 300;
    }

    public static boolean ok(HttpResponse httpResponse) {
        if (Objects.isNull(httpResponse) || !httpResponse.isSuccessful()) {
            return false;
        }
        return true;
    }

}
