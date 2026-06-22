package com.jd.gie.content.recall.basic.operator.utils;

import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallInvokeParam;
import com.jd.gie.content.recall.basic.operator.third.BasicRecallItem;
import com.jd.gie.core.model.base.EnumInterface;
import com.jd.gie.core.model.util.FieldNameEnumUtils;
import com.jd.gie.framework.common.util.Opt16;
import com.jd.ninen.graphengine.core.utils.CollectionUtils;

import java.util.Map;
import java.util.stream.Collectors;

public class JimInvokeResultParseUtils {

    public static void FillRecallItemExtraInfo(BasicRecallItem item, BasicRecallInvokeParam basicInvokeParam,
            SimpleDoc doc, Map<String, Object> rowSource) {
        if (CollectionUtils.isNotEmpty(basicInvokeParam.extraFields())) {
            item.extData()
                .putAll(basicInvokeParam.extraFields()
                    .stream()
                    .collect(Collectors.toMap(x -> Opt16.ofNullable(FieldNameEnumUtils.getFieldName(x))
                        .map(EnumInterface::getName)
                        .orElse(x), x -> {
                            Object val = doc.getFieldValue(x);
                            if (val != null) {
                                return val;
                            }
                            if (rowSource != null && rowSource.get(x) != null) {
                                return rowSource.get(x);
                            }
                            if (basicInvokeParam.source() != null && basicInvokeParam.source().get(x) != null) {
                                return basicInvokeParam.source().get(x);
                            }
                            return "";
                        })));
        }
        else {
            if (basicInvokeParam.outputDefaultExtraFields() || TraceUtils.isTraceDebug()) {
                FillRecallItemDefaultExtraInfo(item, basicInvokeParam, doc, rowSource);
            }
        }
    }

    public static void FillRecallItemDefaultExtraInfo(BasicRecallItem item, BasicRecallInvokeParam invokeParam,
            SimpleDoc doc, Map<String, Object> rowSource) {
        item.extData()
            .putAll(doc.data()
                .entrySet()
                .stream()
                .collect(Collectors.toMap(x -> x.getKey().getName(), Map.Entry::getValue)));

        if (doc.getExtData() != null) {
            item.extData().putAll(doc.getExtData());
        }

        if (invokeParam.source() != null) {
            item.extData().putAll(invokeParam.source());
        }

        if (rowSource != null) {
            item.extData().putAll(rowSource);
        }

        item.extData().put("dataSource", invokeParam.recallConfig().getDataSource(invokeParam.processContext()));
    }

    public static void patchRecallConfigValue(BasicRecallItem item, BasicRecallInvokeParam invokeParam) {
        patchRecallConfigValue(item, invokeParam.rowConfig());
    }

    public static void patchRecallConfigValue(BasicRecallItem item, Map<String, Object> rowConfig) {
        if (rowConfig != null) {
            item.extData().putAll(rowConfig);
        }
    }

}
