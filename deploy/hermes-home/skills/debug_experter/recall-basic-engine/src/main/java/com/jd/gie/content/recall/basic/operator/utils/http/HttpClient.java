package com.jd.gie.content.recall.basic.operator.utils.http;

import com.jd.gie.content.recall.basic.model.HttpConfig;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class HttpClient {

    private String host;

    private int port;

    private HttpConfig httpConfig;

}
