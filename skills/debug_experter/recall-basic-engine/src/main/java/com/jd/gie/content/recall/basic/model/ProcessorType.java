package com.jd.gie.content.recall.basic.model;

public enum ProcessorType {

    RECALL("recall"), TRIGGER("trigger"), CONTEXT("context"), ADAPTOR("adaptor"), MERGE("merge"), NORMAL("normal");

    private final String type;

    ProcessorType(String type) {
        this.type = type;
    }

    public static ProcessorType getType(String type) {
        for (ProcessorType processorType : ProcessorType.values()) {
            if (processorType.type.equals(type)) {
                return processorType;
            }
        }
        return null;
    }

}
