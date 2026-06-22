package com.jd.gie.content.recall.basic.operator.others;

import com.google.common.base.Joiner;
import com.jd.gie.core.model.base.AllFieldName;
import com.jd.gie.core.model.base.FieldNameEnum;
import com.jd.gie.core.model.common.v2.annotation.ConfigInit;
import com.jd.gie.core.model.consts.StringPool;
import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import com.jd.gie.core.model.util.FieldNameEnumUtils;
import com.jd.gie.framework.common.config.context.ProcessContext;
import com.jd.gie.framework.common.model.features.ContentLiveItemFeature;
import com.jd.gie.framework.infrastructure.domain.AbstractCombineBaseProcessorImpl;
import com.jd.ninen.graphengine.common.v2.ProcessorConfig;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.MapUtils;
import org.springframework.util.CollectionUtils;

import java.text.DecimalFormat;
import java.util.*;
import java.util.stream.Collectors;

import static com.jd.gie.biz.BasicRecallFieldNameEnums.brAppDebug;

@Slf4j
public class AppDebugProcessor extends AbstractCombineBaseProcessorImpl {

    private static final String APP_DEBUG_KEY = "enableADbug";

    private static final String VIDEO_TAG = "VideoTag";

    private static final String PRODUCT_WORDS = "ProductWords";

    private static final String NULL_PLACEHOLDER = "null";

    private static final DecimalFormat DECIMAL_FORMAT = new DecimalFormat("#.####");

    @ConfigInit(name = "appDebugFields", nameCn = "app debug需要返回的字段", desc = "app debug需要返回的字段")
    private Map<String, String> appDebugFields;

    @Override
    protected void doInit(ProcessorConfig processorConfig) {

    }

    @Override
    public DataSet<Row> doExecute(ProcessContext processContext, DataSet<Row> dataSet) {
        ProcessContext.Request request = processContext.getRequest();
        Map<String, Object> extend = request.getExtend();
        boolean enableAppDebug = (boolean) Optional.ofNullable(extend).map(map -> map.get(APP_DEBUG_KEY)).orElse(false);
        if (!enableAppDebug) {
            return dataSet;
        }

        try {
            dataSet.getData().forEach(row -> {
                Map<String, String> appDebugMap = handleAppDebug(request, row);
                row.setFieldValue(brAppDebug, appDebugMap);
            });

            return dataSet;
        }
        catch (Exception e) {
            LogUtil.error("生成app端debug信息失败", e);
        }

        return dataSet;
    }

    private Map<String, String> handleAppDebug(ProcessContext.Request request, Row row) {
        Map<String, String> appDebugMap = new HashMap<>();
        appDebugMap.put("source", "algo");
        appDebugMap.put("ID", row.getId());

        Double recallScore = row.<Double>getFieldValue(AllFieldName.recallScore);
        String roadGroupName = row.getFieldValue(AllFieldName.roadGroupName);
        String recallId = row.getFieldValue(AllFieldName.recallId);
        Double rankerScore = row.<Double>getFieldValue(AllFieldName.rankerScore);
        List<String> modelName = row.getFieldValue(AllFieldName.modelName);
        Long authorId = row.<Long>getFieldValue(ContentLiveItemFeature.author_id);
        Integer deliverMode = row.<Integer>getFieldValue(AllFieldName.deliverMode);

        String rc = String.format("%.4f", recallScore) + StringPool.DASH + roadGroupName + StringPool.DASH + recallId;
        appDebugMap.put("rc", rc);

        String rk = String.format("%.4f", rankerScore) + StringPool.DASH + modelName;
        appDebugMap.put("rk", rk);

        // String rr = String.format("%.4f", rankerScore) + StringPool.DASH + recallId;
        // appDebugMap.put("rr", rr);

        String aId = authorId + StringPool.DASH + deliverMode;

        Map<Object, Object> extData = row.getExtData();
        if (MapUtils.isNotEmpty(extData) && extData.values().stream().anyMatch(Objects::nonNull)) {
            StringBuilder aIdBuilder = new StringBuilder(aId).append(StringPool.DASH);

            Object videoTagValue = extData.get(VIDEO_TAG);
            aIdBuilder.append(videoTagValue != null ? videoTagValue.toString() : NULL_PLACEHOLDER);

            Object productWords = extData.get(PRODUCT_WORDS);
            if (productWords instanceof List) {
                List<String> productWordsList = (List<String>) productWords;
                if (!CollectionUtils.isEmpty(productWordsList)) {
                    int count = Math.min(productWordsList.size(), 3);
                    List<String> filteredProductWordsList = productWordsList.subList(0, count);

                    aIdBuilder.append(StringPool.DASH).append(String.join(StringPool.DASH, filteredProductWordsList));
                }
            }

            aId = aIdBuilder.toString();
            appDebugMap.put("a_id", aId);
        }

        addExtraAppDebugInfo(request, row, appDebugMap);

        return appDebugMap;
    }

    private void addExtraAppDebugInfo(ProcessContext.Request request, Row row, Map<String, String> appDebugMap) {
        if (CollectionUtils.isEmpty(appDebugFields)) {
            return;
        }

        Map<String, String> extraInfo = new HashMap<>();
        for (Map.Entry<String, String> entry : appDebugFields.entrySet()) {
            String entryKey = entry.getKey();
            String entryValue = entry.getValue();

            String value = getValueFromMaps(request, entryKey);

            if (value != null) {
                extraInfo.put(entryValue, value);
                continue;
            }

            FieldNameEnum fieldName = FieldNameEnumUtils.getFieldName(entryKey);
            if (fieldName != null) {
                Object fieldValue = row.getFieldValue(fieldName);
                if (fieldValue != null) {
                    value = formatFieldValue(fieldName, fieldValue, entryKey);
                    if (value != null) {
                        extraInfo.put(entryValue, value);
                    }
                }
            }
        }

        appDebugMap.putAll(extraInfo);
    }

    private String getValueFromMaps(ProcessContext.Request request, String key) {
        Object extValue = Optional.ofNullable(request.getExt()).map(ext -> ext.get(key)).orElse(null);
        if (extValue != null) {
            return String.valueOf(extValue);
        }

        return Optional.ofNullable(request.getExtRecallParam()).map(ext -> ext.get(key)).orElse(null);
    }

    private String formatFieldValue(FieldNameEnum fieldName, Object fieldValue, String key) {
        FieldNameEnum.FieldType fieldType = fieldName.getFieldType();
        if (fieldType == FieldNameEnum.FieldType.FLOAT || fieldType == FieldNameEnum.FieldType.DOUBLE) {
            return String.format("%.4f", (double) fieldValue);
        }

        if (AllFieldName.modelScore.getName().equals(key)) {
            return specialFormatModelScore(fieldValue);
        }

        return fieldValue.toString();
    }

    private String specialFormatModelScore(Object value) {
        Map<String, List<Double>> modelScore = (Map<String, List<Double>>) value;
        if (modelScore == null) {
            return null;
        }
        return Joiner.on("&")
            .join(modelScore.entrySet()
                .stream()
                .map(e -> e.getKey() + "="
                        + Joiner.on("|")
                            .join(e.getValue().stream().map(DECIMAL_FORMAT::format).collect(Collectors.toList())))
                .collect(Collectors.toList()));
    }

}
