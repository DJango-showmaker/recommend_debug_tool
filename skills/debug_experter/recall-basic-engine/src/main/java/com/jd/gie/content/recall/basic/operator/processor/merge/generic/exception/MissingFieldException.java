package com.jd.gie.content.recall.basic.operator.processor.merge.generic.exception;

/**
 * Exception thrown when a required field is missing in BasicRecallItem during strategy
 * execution.
 */
public class MissingFieldException extends RuntimeException {

    private final String fieldName;

    public MissingFieldException(String fieldName) {
        super("Missing required field: " + fieldName);
        this.fieldName = fieldName;
    }

    public String getFieldName() {
        return fieldName;
    }

}
