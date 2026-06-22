package com.jd.gie.content.recall.basic.operator.utils;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Opt;
import cn.hutool.core.util.EnumUtil;
import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.deser.ContextualDeserializer;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import org.apache.commons.lang3.math.NumberUtils;

import java.io.IOException;

import static com.jd.gie.framework.common.util.MvelHelper.ROW_VAR_VALUE;

public class EnumDeserializer extends StdDeserializer<Enum<?>> implements ContextualDeserializer {

    private final Class<?> targetClass;

    public EnumDeserializer() {
        this(null, null);
    }

    public EnumDeserializer(Class<?> vc, Class<?> targetClass) {
        super(vc);
        this.targetClass = targetClass;
    }

    @Override
    public Enum<?> deserialize(JsonParser jsonParser, DeserializationContext deserializationContext)
            throws IOException {
        String value = ((JsonNode) jsonParser.getCodec().readTree(jsonParser)).asText();
        Object enumValue = Opt
            .ofTry(() -> CollUtil.indexOf(EnumUtil.getFieldValues((Class) targetClass, ROW_VAR_VALUE),
                    o -> StrUtil.toStringOrEmpty(o).equals(value)))
            .filter(integer -> integer != null && !NumberUtils.INTEGER_MINUS_ONE.equals(integer))
            .map(integer -> EnumUtil.getEnumAt((Class) targetClass, integer))
            .orElse(null);
        return (Enum) enumValue;
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext deserializationContext, BeanProperty property) {
        if (property != null) {
            Class<?> rawClass = property.getType().getRawClass();
            return new EnumDeserializer(rawClass, rawClass);
        }
        return this;
    }

}
