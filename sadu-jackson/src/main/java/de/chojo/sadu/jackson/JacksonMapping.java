/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import de.chojo.sadu.mapper.MapperConfig;
import de.chojo.sadu.mapper.MapperFallback;
import de.chojo.sadu.mapper.RowMapperRegistry;
import de.chojo.sadu.mapper.rowmapper.RowMapper;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.SettableBeanProperty;
import tools.jackson.databind.deser.bean.BeanDeserializerBase;

import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Maps rows onto records and beans with Jackson, for classes that have no mapper of their own.
 * <p>
 * Set it as the fallback of a registry:
 * <pre>{@code
 * new RowMapperRegistry()
 *         .register(PostgresqlMapper.getDefaultMapper())
 *         .fallback(JacksonMapping.create(objectMapper));
 * }</pre>
 * Each column is matched to a property by its name, ignoring case and underscores, so {@code created_at} fills
 * {@code createdAt}. The column is read as the type of its property, and the value is handed to Jackson as it is, so
 * Jackson builds the object with the creators, names and defaults it would use for JSON. Columns without a property
 * are ignored.
 * <p>
 * Time values are read in a fixed zone, UTC unless set with {@link #withZone(ZoneId)}. A timestamp without zone is
 * taken as a wall clock time in that zone when it fills an instant, and as it is stored when it fills a local date or
 * time; the zone of the JVM is never used. A value that cannot be read or converted fails the row with a
 * {@link de.chojo.sadu.mapper.exceptions.MappingException} naming the column and the property.
 */
public final class JacksonMapping implements MapperFallback {
    private final ObjectMapper mapper;
    private final ZoneId zone;
    private final Map<MappingKey, Optional<RowMapper<?>>> cache = new ConcurrentHashMap<>();

    private JacksonMapping(ObjectMapper mapper, ZoneId zone) {
        this.mapper = mapper;
        this.zone = zone;
    }

    /**
     * Creates a mapping with the object mapper of the project, reading time values in UTC.
     *
     * @param mapper the object mapper
     * @return the mapping
     */
    public static JacksonMapping create(ObjectMapper mapper) {
        return new JacksonMapping(mapper, ZoneOffset.UTC);
    }

    /**
     * A copy of this mapping that reads time values in another zone.
     *
     * @param zone the zone
     * @return the copy
     */
    public JacksonMapping withZone(ZoneId zone) {
        return new JacksonMapping(mapper, zone);
    }

    /**
     * The zone time values are read in.
     *
     * @return the zone
     */
    public ZoneId zone() {
        return zone;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Optional<RowMapper<T>> mapper(
            Class<T> clazz, ResultSetMetaData meta, MapperConfig config, RowMapperRegistry registry)
            throws SQLException {
        MappingKey key = MappingKey.of(registry, clazz, meta, config);
        Optional<RowMapper<?>> cached = cache.get(key);
        if (cached == null) {
            cached = build(clazz, meta, config, registry).map(mapper -> (RowMapper<?>) mapper);
            cache.put(key, cached);
        }
        return cached.map(mapper -> (RowMapper<T>) mapper);
    }

    private <T> Optional<RowMapper<T>> build(
            Class<T> clazz, ResultSetMetaData meta, MapperConfig config, RowMapperRegistry registry)
            throws SQLException {
        JavaType type = mapper.constructType(clazz);
        ValueDeserializer<Object> deserializer =
                mapper._deserializationContext().findRootValueDeserializer(type);
        if (!(deserializer instanceof BeanDeserializerBase bean)) return Optional.empty();
        List<SettableBeanProperty> properties = properties(bean);
        if (properties.isEmpty()) return Optional.empty();
        ColumnReaders readers = new ColumnReaders(registry, zone, mapper);
        Optional<List<PropertyColumn>> columns = PropertyColumn.match(properties, meta, config, readers);
        return columns.map(matched -> new JacksonRowMapper<>(clazz, mapper, matched).rowMapper());
    }

    private static List<SettableBeanProperty> properties(BeanDeserializerBase bean) {
        List<SettableBeanProperty> properties = new ArrayList<>();
        Iterator<SettableBeanProperty> creator = bean.creatorProperties();
        creator.forEachRemaining(properties::add);
        Iterator<SettableBeanProperty> setters = bean.properties();
        setters.forEachRemaining(property -> {
            if (properties.stream().noneMatch(known -> known.getName().equals(property.getName()))) {
                properties.add(property);
            }
        });
        return properties;
    }
}
