package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.ninen.entity.Item;
import com.jd.ninen.recall.entity.RecallItem;
import com.jd.ninen.recall.entity.RecallItemInner;

import java.util.HashMap;
import java.util.Map;

public class RecallUtils {

    public static Item cloneItem(Item item) {
        if (item == null) {
            return null;
        }
        Item obj = new Item();
        obj.setItemId(item.getItemId());
        obj.setScore(item.getScore());
        obj.setAttr(cloneMap(item.getAttr()));
        obj.setArrayAttr(cloneMap(item.getArrayAttr()));
        return obj;
    }

    public static RecallItemInner cloneRecallItemInner(RecallItemInner item) {
        if (item == null) {
            return null;
        }
        RecallItemInner obj = new RecallItemInner();
        obj.setItemKey(item.getItemKey());
        obj.setDimension(item.getDimension());
        obj.setLastRecallItem(item.getLastRecallItem());
        obj.setItem(cloneItem(item.getItem()));
        obj.setScore(item.getScore());
        obj.setPrerankScore(item.getPrerankScore());
        obj.setExtMap(cloneMap(item.getExtMap()));
        obj.setRoadGroupName(item.getRoadGroupName());
        obj.setReqKeys(cloneMap(item.getReqKeys()));
        obj.setSource(item.getSource());
        obj.setAdditionalDataMap(cloneMap(item.getAdditionalDataMap()));
        return obj;
    }

    public static RecallItem cloneRecallItem(RecallItem item) {
        if (item == null) {
            return null;
        }
        RecallItem obj = new RecallItem();
        obj.setItemKey(item.getItemKey());
        obj.setItemId(item.getItemId());
        obj.setScore(item.getScore());
        obj.setWeight(item.getWeight());
        obj.setLastRecallItem(cloneRecallItemInner(item.getLastRecallItem()));
        obj.setExtMap(cloneMap(item.getExtMap()));
        obj.setExtInfo(cloneMap(item.getExtInfo()));
        obj.setArrayAttr(cloneMap(item.getArrayAttr()));
        obj.setDimension(item.getDimension());
        obj.setRoadGroupName(item.getRoadGroupName());
        obj.setPoolId(item.getPoolId());
        obj.setDeliverMode(item.getDeliverMode());
        obj.setPrerankScore(item.getPrerankScore());
        obj.setAdditionalDataMap(cloneMap(item.getAdditionalDataMap()));
        obj.setReqKeys(cloneMap(item.getReqKeys()));
        return obj;
    }

    private static <K, V> Map<K, V> cloneMap(Map<K, V> map) {
        if (map == null) {
            return null;
        }
        return new HashMap<>(map);
    }

}
