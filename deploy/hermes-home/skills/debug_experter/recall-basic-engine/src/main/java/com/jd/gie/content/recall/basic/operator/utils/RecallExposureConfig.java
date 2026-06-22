package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.gie.content.recall.basic.model.CompareOperationEnum;
import lombok.Data;

@Data
public class RecallExposureConfig {

    private String filterConditionFieldName;

    private Object filterConditionFieldValue;

    private CompareOperationEnum compareOperation;

}
