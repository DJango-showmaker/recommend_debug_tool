package com.jd.gie.content.recall.basic.model;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(fluent = true)
public class TriggerParams {

    private int triggerCount;

    private String triggerSortStrategy;

}
