package com.jd.gie.content.recall.basic.operator.processor;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.google.common.base.Strings;
import com.google.common.collect.Maps;
import com.jd.gie.content.recall.basic.api.FlowProcessor;
import com.jd.gie.content.recall.basic.model.SimpleDoc;
import com.jd.gie.content.recall.basic.model.ProcessorType;
import com.jd.gie.content.recall.basic.operator.MaterialItems;
import com.jd.gie.content.recall.basic.operator.utils.CommonRecallConfig;
import com.jd.gie.content.recall.basic.operator.utils.DataUtils;
import com.jd.gie.content.recall.basic.operator.utils.LocalDocUtils;
import com.jd.gie.content.recall.basic.operator.utils.LogUtil;
import com.jd.gie.framework.common.config.context.ProcessContext;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.Constructor;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 格式转换处理器 支持通过配置的字段映射规则，将输入Row的字段按路径提取并映射到输出Row的指定路径
 * 支持类型转换，可以将Row中的数据从inputType转换为outputType
 * <p>
 * 配置格式： { "outputName": "转换后数据的输出名称", "inputType":
 * "com.jd.gie.content.recall.basic.operator.third.BasicRecallItem", "outputType":
 * "com.jd.gie.content.recall.basic.operator.third.TriggerItem", "fieldMapping": { "输入路径":
 * "输出路径", "recallItemKey": "triggerKey", "matchScore": "triggerScore" } }
 */
@Slf4j
@Data
public class FormatTransProcessor extends FlowProcessor {

    private String outputName;

    private Map<String, String> fieldMapping;

    private String inputType;

    private String outputType;

    private CommonRecallConfig recallConfig = new CommonRecallConfig();

    @Override
    protected boolean dataSetUp() {
        vertex.getAnonymousDependency(0).getTarget().declareType(MaterialItems.class);
        vertex.getAnonymousEmit(0).declareType(ProcessContext.class);
        return true;
    }

    @Override
    protected Object doInitProcessorConfig(Map<String, Object> processorConfig, CommonRecallConfig config) {
        super.doInitProcessorConfig(processorConfig, config);
        // 获取输出名称
        outputName = (String) processorConfig.get("outputName");
        if (Strings.isNullOrEmpty(outputName)) {
            outputName = "formatTransResult"; // 默认输出名称
        }

        // 获取输入和输出类型配置
        inputType = (String) processorConfig.get("inputType");
        outputType = (String) processorConfig.get("outputType");

        // 获取字段映射配置
        Object fieldMappingObj = processorConfig.get("fieldMapping");
        if (fieldMappingObj instanceof Map) {
            fieldMapping = (Map<String, String>) fieldMappingObj;
        }
        else {
            fieldMapping = Maps.newHashMap();
        }

        LogUtil.info(
                "FormatTransProcessor initialized with outputName: {}, inputType: {}, outputType: {}, fieldMapping: {}",
                outputName, inputType, outputType, fieldMapping);

        return fieldMapping;
    }

    @Override
    protected int doProcess() {
        MaterialItems temp = getAnonymousInput(MaterialItems.class, 0);
        ProcessContext processContext = vertex.getGraphContext(ProcessContext.class);
        List<SimpleDoc> data = temp.data();

        List<SimpleDoc> result = data.stream().map(this::transformRow).collect(Collectors.toList());

        // 将结果放入上下文
        processContext.addContextData(outputName, result);

        return emitOutputData(processContext, 0, ProcessContext.class, result.size());
    }

    /**
     * 转换单个Row对象
     */
    private SimpleDoc transformRow(SimpleDoc inputDoc) {
        SimpleDoc outputDoc = new SimpleDoc();

        // 复制原始Row的基本信息
        outputDoc.setId(inputDoc.getId());
        outputDoc.setType(inputDoc.getType());

        // 执行字段映射
        for (Map.Entry<String, String> mapping : fieldMapping.entrySet()) {
            String sourcePath = mapping.getKey();
            String targetPath = mapping.getValue();

            try {
                // 从源路径提取值
                Object value = extractValueFromPath(inputDoc, sourcePath);

                if (value != null) {
                    setValueToPath(outputDoc, targetPath, value);
                }
            }
            catch (Exception e) {
                LogUtil.warn("Failed to map field from '{}' to '{}' for row {}: {}", sourcePath, targetPath,
                        inputDoc.getId(), e.getMessage());
            }
        }

        return outputDoc;
    }

    /**
     * 从指定路径提取值 支持多级路径，如 "user.profile.age" 支持从指定类型的对象中提取值
     */
    private Object extractValueFromPath(SimpleDoc doc, String path) {
        if (Strings.isNullOrEmpty(path)) {
            return null;
        }

        // 如果配置了inputType，先尝试从指定类型的对象中提取
        if (!Strings.isNullOrEmpty(inputType)) {
            Object inputObject = getTypedObjectFromRow(doc, inputType);
            if (inputObject != null) {
                return DataUtils.getValueByPath(inputObject, path);
            }
        }

        // 回退到row属性的提取方式
        return LocalDocUtils.getDocProperty(doc, path);
    }

    /**
     * 从Row中获取指定类型的对象
     */
    private Object getTypedObjectFromRow(SimpleDoc row, String typeName) {
        try {
            Class<?> clazz = Class.forName(typeName);

            // 遍历Row中的所有字段，查找匹配类型的对象
            for (Map.Entry<?, Object> entry : row.data().entrySet()) {
                Object value = entry.getValue();
                if (value != null && clazz.isAssignableFrom(value.getClass())) {
                    return value;
                }
            }
        }
        catch (ClassNotFoundException e) {
            LogUtil.warn("Class not found: {}", typeName);
        }

        return null;
    }

    /**
     * 将值设置到指定路径 支持多级路径创建，如 "user.profile.age" 会创建嵌套的Map结构 支持设置到指定类型的对象中
     */
    private void setValueToPath(SimpleDoc doc, String path, Object value) {
        if (Strings.isNullOrEmpty(path)) {
            return;
        }

        // 如果配置了outputType，尝试创建或获取目标类型对象
        if (!Strings.isNullOrEmpty(outputType)) {
            Object outputObject = getOrCreateTypedObjectInRow(doc, outputType);
            if (outputObject != null) {
                setFieldValueToObject(outputObject, path, value);
                return;
            }
        }

        String[] pathParts = path.split("\\.");

        if (pathParts.length == 1) {
            // 单级路径，直接设置
            doc.setFieldValue(path, value);
        }
        else {
            // 多级路径，需要创建嵌套结构
            createNestedStructure(doc, pathParts, value);
        }
    }

    /**
     * 从Row中获取或创建指定类型的对象
     */
    private Object getOrCreateTypedObjectInRow(SimpleDoc doc, String typeName) {
        try {
            Class<?> clazz = Class.forName(typeName);

            // 先尝试从Row中查找已存在的对象
            Set<Object> keys = doc.dataAllKeys();
            for (Object key : keys) {
                Object value = doc.getFieldValue(String.valueOf(key));
                if (value != null && clazz.isAssignableFrom(value.getClass())) {
                    return value;
                }
            }

            // 如果没有找到，创建新对象
            Constructor<?> constructor = clazz.getDeclaredConstructor();
            Object newObject = constructor.newInstance();

            // 将新对象存储到Row中，使用类的简单名称作为字段名
            String fieldName = clazz.getSimpleName().toLowerCase();
            doc.setFieldValue(fieldName, newObject);

            return newObject;
        }
        catch (Exception e) {
            LogUtil.warn("Failed to create object of type {}: {}", typeName, e.getMessage());
        }

        return null;
    }

    /**
     * 向对象设置字段值
     */
    private void setFieldValueToObject(Object obj, String fieldName, Object value) {
        try {
            // 使用反射设置字段值
            java.lang.reflect.Field field = obj.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(obj, value);
        }
        catch (Exception e) {
            // 如果反射失败，尝试使用setter方法
            try {
                String setterName = "set" + fieldName.substring(0, 1).toUpperCase() + fieldName.substring(1);
                java.lang.reflect.Method setter = obj.getClass().getMethod(setterName, value.getClass());
                setter.invoke(obj, value);
            }
            catch (Exception ex) {
                // 尝试fluent风格的setter（lombok @Accessors(fluent = true)）
                try {
                    java.lang.reflect.Method fluentSetter = obj.getClass().getMethod(fieldName, value.getClass());
                    fluentSetter.invoke(obj, value);
                }
                catch (Exception exc) {
                    LogUtil.warn("Failed to set field '{}' to object of type {}: {}", fieldName,
                            obj.getClass().getSimpleName(), exc.getMessage());
                }
            }
        }
    }

    /**
     * 创建嵌套结构并设置值
     */
    private void createNestedStructure(SimpleDoc doc, String[] pathParts, Object value) {
        String rootField = pathParts[0];

        // 获取或创建根级对象
        Object rootObj = doc.getFieldValue(rootField);
        Map<String, Object> rootMap;

        if (rootObj instanceof Map) {
            rootMap = (Map<String, Object>) rootObj;
        }
        else if (rootObj instanceof String) {
            // 尝试解析为JSON
            try {
                JSONObject jsonObj = JSON.parseObject((String) rootObj);
                rootMap = jsonObj != null ? jsonObj.getInnerMap() : new HashMap<>();
            }
            catch (Exception e) {
                rootMap = new HashMap<>();
            }
        }
        else {
            rootMap = new HashMap<>();
        }

        // 构建嵌套路径
        Map<String, Object> currentMap = rootMap;
        for (int i = 1; i < pathParts.length - 1; i++) {
            String part = pathParts[i];
            Object nextObj = currentMap.get(part);

            Map<String, Object> nextMap;
            if (nextObj instanceof Map) {
                nextMap = (Map<String, Object>) nextObj;
            }
            else {
                nextMap = new HashMap<>();
                currentMap.put(part, nextMap);
            }
            currentMap = nextMap;
        }

        // 设置最终值
        String finalKey = pathParts[pathParts.length - 1];
        currentMap.put(finalKey, value);

        // 将根级对象设置回Row
        doc.setFieldValue(rootField, rootMap);
    }

    @Override
    public ProcessorType getProcessorType() {
        return ProcessorType.NORMAL;
    }

}
