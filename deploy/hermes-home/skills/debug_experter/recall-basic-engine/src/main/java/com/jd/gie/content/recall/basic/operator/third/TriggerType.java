package com.jd.gie.content.recall.basic.operator.third;

import lombok.Getter;

public enum TriggerType {

    SKU(1, "sku"), CID3(2, "cid3"), SHOP(3, "shop"), BRAND(4, "brand"), AUTHOR(5, "author"), ITEM(6, "item"),
    QUERY(7, "query"), TAG(8, "tag"), STORE(9, "store"), CID2(10, "cid2"), CID1(11, "cid1");

    TriggerType(int type, String triggerName) {
        this.value = type;
        this.triggerName = triggerName;
    }

    @Getter
    private static final java.util.Map<Integer, TriggerType> TYPE_MAP;

    @Getter
    private static final java.util.Map<String, TriggerType> TRIGGER_NAME_MAP;

    static {
        TriggerType[] values = TriggerType.values();
        TYPE_MAP = new java.util.HashMap<>(values.length);
        TRIGGER_NAME_MAP = new java.util.HashMap<>(values.length);
        for (TriggerType type : values) {
            TYPE_MAP.put(type.value, type);
            TRIGGER_NAME_MAP.put(type.triggerName, type);
        }
    }

    @Getter
    private final int value;

    @Getter
    private final String triggerName;

    public static TriggerType getValue(int value) {
        return TYPE_MAP.get(value);
    }

    public static TriggerType getByTriggerName(String triggerName) {
        return TRIGGER_NAME_MAP.get(triggerName);
    }

}
