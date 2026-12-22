package com.eaio.common.util;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

public class SensitiveSerializer extends ValueSerializer<String> {

    @Override
    public ValueSerializer<?> createContextual(SerializationContext context, BeanProperty property) {
        Sensitive sensitive = property == null ? null : property.getAnnotation(Sensitive.class);
        SensitiveType type = sensitive == null ? SensitiveType.MOBILE : sensitive.type();
        return new OfType(type, sensitive == null ? 0 : sensitive.prefixKeep(),
                sensitive == null ? 0 : sensitive.suffixKeep());
    }

    @Override
    public void serialize(String value, JsonGenerator generator, SerializationContext context) {
        generator.writeString(SensitiveUtils.mask(value, SensitiveType.MOBILE));
    }

    private static final class OfType extends ValueSerializer<String> {

        private final SensitiveType type;
        private final int prefixKeep;
        private final int suffixKeep;

        private OfType(SensitiveType type, int prefixKeep, int suffixKeep) {
            this.type = type;
            this.prefixKeep = prefixKeep;
            this.suffixKeep = suffixKeep;
        }

        @Override
        public void serialize(String value, JsonGenerator generator, SerializationContext context) {
            String masked = type == SensitiveType.CUSTOM
                    ? SensitiveUtils.mask(value, prefixKeep, suffixKeep)
                    : SensitiveUtils.mask(value, type);
            generator.writeString(masked);
        }
    }
}
