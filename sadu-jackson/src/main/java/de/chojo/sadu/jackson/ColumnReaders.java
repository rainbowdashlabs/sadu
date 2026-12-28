/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import de.chojo.sadu.mapper.RowMapperRegistry;
import de.chojo.sadu.mapper.reader.StandardReader;
import de.chojo.sadu.mapper.reader.ValueReader;
import de.chojo.sadu.mapper.wrapper.Row;
import de.chojo.sadu.queries.converter.ConverterInstances;
import de.chojo.sadu.queries.converter.SaduConverter;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.deser.SettableBeanProperty;
import tools.jackson.databind.deser.bean.BeanDeserializerBase;

import java.sql.Array;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/**
 * Chooses how a column is read for the type of the property it fills.
 * <ul>
 *     <li>A property with {@link SaduConverter} is read with the converter set on it.</li>
 *     <li>Instants, offset and zoned values go through the time readers in the zone of the mapping. In a column that
 *     is not a date or time type, epoch milliseconds, as SQLite stores a timestamp, are taken as the instant and come
 *     back in the zone of the mapping.</li>
 *     <li>Local dates, times and date times of a column with zone are its instant in the zone of the mapping. Of a
 *     column without zone they are the stored value: text and epoch numbers, as SQLite stores them, are converted
 *     here; other values are read typed where the driver supports it, else converted from what it returns.</li>
 *     <li>A time of day stored as text or a number gets the offset the zone of the mapping had on 1970-01-01.</li>
 *     <li>JSON is parsed from a JSON column for any property but a string, and from text for a property that is an
 *     object, a map or a collection when it starts with a brace or a bracket; other text stays text, so a value
 *     Jackson builds from a string keeps working. Array columns keep their elements.</li>
 *     <li>Other types use the column mapping the registry holds for them, else {@code getObject}; arrays become
 *     lists.</li>
 * </ul>
 */
final class ColumnReaders {
    private static final Set<String> JSON_TYPES = Set.of("json", "jsonb");
    private static final Set<String> ZONED_TYPES = Set.of("timestamptz", "timestamp with time zone");
    private static final Map<Class<?>, Class<?>> BOXED = Map.of(
            boolean.class, Boolean.class,
            byte.class, Byte.class,
            short.class, Short.class,
            int.class, Integer.class,
            long.class, Long.class,
            float.class, Float.class,
            double.class, Double.class,
            char.class, Character.class);

    private final RowMapperRegistry registry;
    private final ZoneId zone;
    private final ObjectMapper mapper;

    ColumnReaders(RowMapperRegistry registry, ZoneId zone, ObjectMapper mapper) {
        this.registry = registry;
        this.zone = zone;
        this.mapper = mapper;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    ColumnReader forProperty(SettableBeanProperty property, String columnType) {
        SaduConverter converter = property.getAnnotation(SaduConverter.class);
        if (converter != null) {
            ValueReader reader = ConverterInstances.of(converter);
            return (row, index) -> row.get(index, reader);
        }
        return forType(property.getType(), columnType);
    }

    ColumnReader forType(JavaType propertyType, String columnType) {
        Class<?> type = BOXED.getOrDefault(propertyType.getRawClass(), propertyType.getRawClass());
        String column = columnType.toLowerCase(Locale.ROOT);
        ColumnReader time =
                timeReader(type, ZONED_TYPES.contains(column), column.contains("time") || column.contains("date"));
        if (time != null) return time;
        if (JSON_TYPES.contains(column) && type != String.class)
            return (row, index) -> mapper.readTree(row.getString(index));
        if (structured(propertyType) && !column.startsWith("_") && !column.endsWith("array")) {
            return json(plain(type));
        }
        return plain(type);
    }

    private ColumnReader plain(Class<?> type) {
        var columnMapping = registry.columnMapping(type);
        if (columnMapping.isPresent()) return columnMapping.get()::map;
        return (row, index) -> {
            Object value = row.getObject(index);
            if (value instanceof Array array) return Arrays.asList((Object[]) array.getArray());
            return value;
        };
    }

    private ColumnReader json(ColumnReader reader) {
        return (row, index) -> {
            Object value = reader.read(row, index);
            return value instanceof String text && looksLikeJson(text) ? mapper.readTree(text) : value;
        };
    }

    private static boolean looksLikeJson(String text) {
        String trimmed = text.stripLeading();
        return trimmed.startsWith("{") || trimmed.startsWith("[");
    }

    private boolean structured(JavaType type) {
        if (type.isContainerType()) return true;
        if (type.isEnumType()
                || type.isPrimitive()
                || type.getRawClass().getName().startsWith("java.")) return false;
        return mapper._deserializationContext().findRootValueDeserializer(type) instanceof BeanDeserializerBase;
    }

    private ColumnReader timeReader(Class<?> type, boolean zoned, boolean temporal) {
        boolean epoch = !temporal;
        if (type == Instant.class) return epochOr(epoch, instant -> instant, StandardReader.instant(zone));
        if (type == OffsetDateTime.class) {
            return epochOr(
                    epoch, instant -> instant.atZone(zone).toOffsetDateTime(), StandardReader.offsetDateTime(zone));
        }
        if (type == ZonedDateTime.class) {
            return epochOr(epoch, instant -> instant.atZone(zone), StandardReader.zonedDateTime(zone));
        }
        if (type == OffsetTime.class) return this::offsetTime;
        if (type == LocalDateTime.class) {
            return zoned ? inZone(ZonedDateTime::toLocalDateTime) : stored(LocalDateTime.class, this::localDateTime);
        }
        if (type == LocalDate.class) {
            return zoned ? inZone(ZonedDateTime::toLocalDate) : stored(LocalDate.class, this::localDate);
        }
        if (type == LocalTime.class) {
            return zoned ? inZone(ZonedDateTime::toLocalTime) : stored(LocalTime.class, this::localTime);
        }
        return null;
    }

    private static ColumnReader epochOr(boolean epoch, Function<Instant, Object> convert, ValueReader<?, ?> reader) {
        if (!epoch) return (row, index) -> row.get(index, reader);
        return (row, index) -> {
            Object stored = row.getObject(index);
            if (stored instanceof Number epochMillis)
                return convert.apply(Instant.ofEpochMilli(epochMillis.longValue()));
            if (stored instanceof String text && isDigits(text)) {
                return convert.apply(Instant.ofEpochMilli(Long.parseLong(text)));
            }
            return row.get(index, reader);
        };
    }

    private static boolean isDigits(String text) {
        String digits = text.startsWith("-") ? text.substring(1) : text;
        return !digits.isEmpty() && digits.chars().allMatch(Character::isDigit);
    }

    private ColumnReader inZone(Function<ZonedDateTime, Object> part) {
        return (row, index) -> part.apply(row.get(index, StandardReader.zonedDateTime(zone)));
    }

    private Object offsetTime(Row row, int index) throws SQLException {
        Object stored = row.getObject(index);
        if (stored instanceof String || stored instanceof Number) {
            return LocalDate.EPOCH
                    .atTime(localTime(stored))
                    .atZone(zone)
                    .toOffsetDateTime()
                    .toOffsetTime();
        }
        return row.get(index, StandardReader.offsetTime(zone));
    }

    private static <T> ColumnReader stored(Class<T> type, Function<Object, T> convert) {
        AtomicBoolean typedUnsupported = new AtomicBoolean();
        return (row, index) -> {
            Object stored = row.getObject(index);
            if (stored instanceof String || stored instanceof Number) return convert.apply(stored);
            if (!typedUnsupported.get()) {
                try {
                    T value = row.getObject(index, type);
                    if (value != null) return value;
                } catch (SQLFeatureNotSupportedException e) {
                    typedUnsupported.set(true);
                } catch (SQLException e) {
                    return convert.apply(stored);
                }
            }
            return convert.apply(stored);
        };
    }

    private LocalDateTime localDateTime(Object value) {
        return switch (value) {
            case LocalDateTime dateTime -> dateTime;
            case Timestamp timestamp -> timestamp.toLocalDateTime();
            case OffsetDateTime dateTime -> dateTime.atZoneSameInstant(zone).toLocalDateTime();
            case Number epochMillis ->
                Instant.ofEpochMilli(epochMillis.longValue()).atZone(zone).toLocalDateTime();
            case Object other -> LocalDateTime.parse(other.toString().replace(' ', 'T'));
        };
    }

    private LocalDate localDate(Object value) {
        return switch (value) {
            case LocalDate date -> date;
            case Date date -> date.toLocalDate();
            case Number epochMillis ->
                Instant.ofEpochMilli(epochMillis.longValue()).atZone(zone).toLocalDate();
            case String text when text.length() == 10 -> LocalDate.parse(text);
            case Object other -> localDateTime(other).toLocalDate();
        };
    }

    private LocalTime localTime(Object value) {
        return switch (value) {
            case LocalTime time -> time;
            case Time time -> time.toLocalTime();
            case Number epochMillis ->
                Instant.ofEpochMilli(epochMillis.longValue()).atZone(zone).toLocalTime();
            case String text when text.indexOf(' ') < 0 && text.indexOf('T') < 0 -> LocalTime.parse(text);
            case Object other -> localDateTime(other).toLocalTime();
        };
    }
}
