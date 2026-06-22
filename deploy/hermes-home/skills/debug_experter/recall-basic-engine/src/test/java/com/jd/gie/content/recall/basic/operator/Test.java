package com.jd.gie.content.recall.basic.operator;

import cn.hutool.core.map.MapUtil;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.util.Opt16;

import java.util.Map;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brPoolId;
import static com.jd.gie.framework.common.util.BusinessStringPool.REQUEST_ID;

public class Test {

    public static void main(String[] args) {
        Row r = new Row();

        Map<String, Object> subPoolId = MapUtil.<String, Object>builder().put("subPoolId", 1).map();

        System.out.printf("");
    }

}
