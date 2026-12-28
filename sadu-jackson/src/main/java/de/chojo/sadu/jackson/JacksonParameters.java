/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import de.chojo.sadu.queries.api.call.adapter.Adapter;
import de.chojo.sadu.queries.api.parameter.ParameterSource;
import de.chojo.sadu.queries.api.parameter.ParameterValue;
import de.chojo.sadu.queries.call.adapter.StandardAdapter;
import de.chojo.sadu.queries.converter.ConverterInstances;
import de.chojo.sadu.queries.converter.SaduConverter;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.ser.BeanPropertyWriter;
import tools.jackson.databind.ser.PropertyWriter;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * Supplies the properties of one object as named parameters, see {@link JacksonMapping#parameters(Object)}.
 */
final class JacksonParameters implements ParameterSource {
    private static final Map<Class<?>, Adapter<?>> STANDARD = Map.ofEntries(
            Map.entry(String.class, StandardAdapter.STRING),
            Map.entry(Short.class, StandardAdapter.SHORT),
            Map.entry(Integer.class, StandardAdapter.INTEGER),
            Map.entry(Long.class, StandardAdapter.LONG),
            Map.entry(Float.class, StandardAdapter.FLOAT),
            Map.entry(Double.class, StandardAdapter.DOUBLE),
            Map.entry(BigDecimal.class, StandardAdapter.BIG_DECIMAL),
            Map.entry(Boolean.class, StandardAdapter.BOOLEAN),
            Map.entry(Byte.class, StandardAdapter.BYTE),
            Map.entry(byte[].class, StandardAdapter.BYTE_ARRAY));

    private final Map<String, Property> exact;
    private final Map<String, Property> normalized;
    private final ObjectMapper mapper;
    private final ZoneId zone;
    private final Map<Class<?>, Adapter<?>> adapters;

    private JacksonParameters(
            Map<String, Property> properties, ObjectMapper mapper, ZoneId zone, Map<Class<?>, Adapter<?>> adapters) {
        this.exact = properties;
        this.normalized = new HashMap<>();
        properties.forEach((name, property) -> normalized.putIfAbsent(PropertyColumn.normalize(name), property));
        this.mapper = mapper;
        this.zone = zone;
        this.adapters = adapters;
    }

    static JacksonParameters of(Object object, ObjectMapper mapper, ZoneId zone, Map<Class<?>, Adapter<?>> adapters) {
        Objects.requireNonNull(object, "The object supplying parameters must not be null.");
        Map<String, Property> properties = new LinkedHashMap<>();
        if (object instanceof Map<?, ?> map) {
            map.forEach((key, value) -> properties.put(String.valueOf(key), new Property(() -> value, null)));
        } else {
            ValueSerializer<Object> serializer =
                    mapper._serializationContext().findValueSerializer(mapper.constructType(object.getClass()));
            Iterator<PropertyWriter> writers = serializer.properties();
            writers.forEachRemaining(writer -> {
                if (writer instanceof BeanPropertyWriter bean) {
                    properties.put(
                            bean.getName(),
                            new Property(() -> bean.get(object), bean.getAnnotation(SaduConverter.class)));
                }
            });
        }
        if (properties.isEmpty() && !(object instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("Jackson writes no properties for %s, so it cannot supply parameters."
                    .formatted(object.getClass().getName()));
        }
        return new JacksonParameters(properties, mapper, zone, adapters);
    }

    @Override
    public Optional<ParameterValue> value(String name) {
        Property property = exact.get(name);
        if (property == null) property = normalized.get(PropertyColumn.normalize(name));
        if (property == null) return Optional.empty();
        return Optional.of(parameter(name, property));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private ParameterValue parameter(String name, Property property) {
        Object value;
        try {
            value = unwrap(property.value().get());
        } catch (Exception e) {
            throw new IllegalArgumentException("Could not read property %s: %s".formatted(name, e.getMessage()), e);
        }
        if (property.converter() != null) {
            return ParameterValue.of(value, (Adapter) ConverterInstances.of(property.converter()));
        }
        if (value == null) return ParameterValue.ofObject(null);
        Adapter adapter = adapter(value);
        if (adapter != null) return ParameterValue.of(value, adapter);
        if (value instanceof LocalDate || value instanceof LocalTime || value instanceof LocalDateTime) {
            return ParameterValue.ofObject(value);
        }
        if (json(value)) return json(name, value);
        return ParameterValue.ofObject(value);
    }

    private static Object unwrap(Object value) {
        return switch (value) {
            case Optional<?> optional -> optional.orElse(null);
            case OptionalInt optional -> optional.isPresent() ? optional.getAsInt() : null;
            case OptionalLong optional -> optional.isPresent() ? optional.getAsLong() : null;
            case OptionalDouble optional -> optional.isPresent() ? optional.getAsDouble() : null;
            case null, default -> value;
        };
    }

    private Adapter<?> configured(Class<?> type) {
        Adapter<?> exactMatch = adapters.get(type);
        if (exactMatch != null) return exactMatch;
        if (type.isAnonymousClass() && type.getSuperclass().isEnum()) {
            Adapter<?> enumMatch = adapters.get(type.getSuperclass());
            if (enumMatch != null) return enumMatch;
        }
        for (var entry : adapters.entrySet()) {
            if (entry.getKey().isAssignableFrom(type)) return entry.getValue();
        }
        return null;
    }

    private Adapter<?> adapter(Object value) {
        Class<?> type = value.getClass();
        Adapter<?> configured = configured(type);
        if (configured != null) return configured;
        if (value instanceof Instant) return StandardAdapter.instant(zone);
        if (value instanceof OffsetDateTime) return StandardAdapter.offsetDateTime(zone);
        if (value instanceof ZonedDateTime) return StandardAdapter.zonedDateTime(zone);
        if (value instanceof OffsetTime) return StandardAdapter.offsetTime(zone);
        if (value instanceof Enum<?>) return StandardAdapter.ENUM;
        return STANDARD.get(type);
    }

    private static boolean json(Object value) {
        if (value instanceof Map<?, ?>
                || value instanceof Collection<?>
                || value.getClass().isArray()) return true;
        if (value instanceof Number || value instanceof CharSequence || value instanceof Character) return false;
        String name = value.getClass().getName();
        return !name.startsWith("java.") && !name.startsWith("javax.");
    }

    private ParameterValue json(String name, Object value) {
        String text;
        try {
            text = mapper.writeValueAsString(value);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(
                    "Could not write property %s as JSON: %s".formatted(name, e.getMessage()), e);
        }
        return new JsonText(text);
    }

    /**
     * A property of the object.
     *
     * @param value     reads the value of the property
     * @param converter the converter set on the property, if any
     */
    private record Property(ValueAccess value, SaduConverter converter) {}

    /** Reads the value of a property. */
    @FunctionalInterface
    private interface ValueAccess {
        Object get() throws Exception;
    }

    /**
     * A JSON text parameter.
     *
     * @param text the JSON
     */
    private record JsonText(String text) implements ParameterValue {
        @Override
        public void apply(PreparedStatement stmt, int index) throws SQLException {
            stmt.setObject(index, text, Types.VARCHAR);
        }
    }
}
