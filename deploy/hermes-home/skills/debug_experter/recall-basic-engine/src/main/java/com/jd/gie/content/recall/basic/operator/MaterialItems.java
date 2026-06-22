package com.jd.gie.content.recall.basic.operator;

import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.content.recall.basic.operator.third.TriggerItem;
import com.jd.gie.framework.common.util.Opt16;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brBasicRecallItem;
import static com.jd.gie.biz.BasicRecallFieldNameEnums.brTriggerItem;

@Data
@Accessors(fluent = true)
public class MaterialItems {

    private final List<SimpleDoc> data;

    public static MaterialItems EMPTY_MATERIAL_ITEMS = new MaterialItems(Collections.emptyList());

    public MaterialItems(List<SimpleDoc> data) {
        if (data == null) {
            this.data = Collections.emptyList();
            return;
        }
        this.data = data;
    }

    public int getOutputCount() {
        return Opt16.of(data).map(List::size).orElse(0);
    }

    public static MaterialItems fromBasicRecallItems(List<BasicRecallItem> data) {
        return new MaterialItems(
                data.stream().map(x -> new SimpleDoc(brBasicRecallItem, x)).collect(Collectors.toList()));
    }

    public static MaterialItems fromTriggerItems(List<TriggerItem> data) {
        return new MaterialItems(data.stream().map(x -> new SimpleDoc(brTriggerItem, x)).collect(Collectors.toList()));
    }

    public List<BasicRecallItem> getBasicRecallItems() {
        return data.stream()
            .map(doc -> doc.<BasicRecallItem>getFieldValue(brBasicRecallItem))
            .filter(Objects::nonNull)
            .collect(Collectors.toList());
    }

    public List<TriggerItem> getTriggerItems() {
        return data.stream()
            .map(doc -> doc.<TriggerItem>getFieldValue(brTriggerItem))
            .filter(Objects::nonNull)
            .collect(Collectors.toList());
    }

}