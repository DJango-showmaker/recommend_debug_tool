package com.jd.gie.content.recall.basic.model;

import lombok.Data;

import java.util.Map;

@Data
public class Ha3RecallConfig extends EmbRecallConfig {

    private String assemblyQuery;

    private Map<String, String> kvPairs;

    private String host;

}
