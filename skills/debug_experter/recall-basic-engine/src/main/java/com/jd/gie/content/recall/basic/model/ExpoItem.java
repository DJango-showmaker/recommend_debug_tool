package com.jd.gie.content.recall.basic.model;

import com.jd.gie.core.model.consts.StringPool;
import lombok.Data;

import java.util.Optional;

@Data
public class ExpoItem {

    private String itemKey;

    private Long timeStamp;

    private String authorId;

    public ExpoItem(String itemKey, Long ts) {
        this.itemKey = itemKey;
        this.timeStamp = ts;
    }

    public ExpoItem(String itemKey, long ts, String authorId) {
        this.itemKey = itemKey;
        this.timeStamp = ts;
        this.authorId = authorId;
    }

    public static ExpoItem deserialization(String expos) {
        String[] parts = expos.split(StringPool.AT);
        if (parts.length >= 2) {
            long timeStamp = Optional.ofNullable(parts[1]).filter(e -> !e.isEmpty()).map(Long::valueOf).orElse(0L);
            if (parts.length >= 3) {
                return new ExpoItem(parts[0], timeStamp, parts[2]);
            }
            else {
                return new ExpoItem(parts[0], timeStamp);
            }
        }
        return null;
    }

    public static String serialize(ExpoItem item) {
        if (item == null) {
            return null;
        }
        if (item.authorId != null) {
            return item.itemKey + StringPool.AT + item.getTimeStamp() + StringPool.AT + item.authorId;
        }
        else {
            return item.itemKey + StringPool.AT + item.getTimeStamp();
        }
    }

}
