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
import de.chojo.sadu.queries.api.call.adapter.Adapter;
import de.chojo.sadu.queries.api.parameter.ParameterSource;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.SettableBeanProperty;
import tools.jackson.databind.deser.bean.BeanDeserializerBase;

import java.lang.invoke.MethodType;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Maps rows onto records and beans with Jackson, for classes that have no mapper of their own, and binds the properties
 * of an object as named parameters, see {@link #parameters(Object)}.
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
    private final Map<Class<?>, Adapter<?>> adapters;
    private final Map<MappingKey, Optional<RowMapper<?>>> cache = new ConcurrentHashMap<>();

    private JacksonMapping(ObjectMapper mapper, ZoneId zone, Map<Class<?>, Adapter<?>> adapters) {
        this.mapper = mapper;
        this.zone = zone;
        this.adapters = Collections.unmodifiableMap(new LinkedHashMap<>(adapters));
    }

    /**
     * Creates a mapping with the object mapper of the project, reading time values in UTC.
     *
     * @param mapper the object mapper
     * @return the mapping
     */
    public static JacksonMapping create(ObjectMapper mapper) {
        return new JacksonMapping(mapper, ZoneOffset.UTC, Map.of());
    }

    /**
     * A copy of this mapping that reads time values in another zone.
     *
     * @param zone the zone
     * @return the copy
     */
    public JacksonMapping withZone(ZoneId zone) {
        return new JacksonMapping(mapper, zone, adapters);
    }

    /**
     * A copy of this mapping that writes parameters of a type with another adapter, for example
     * {@code withAdapter(UUID.class, UUIDAdapter.AS_BYTES)} for binary UUID columns. A property with
     * {@link de.chojo.sadu.queries.converter.SaduConverter} keeps its converter.
     * <p>
     * The adapter applies to values of the type, its subtypes and its implementations, so {@code List.class} covers an
     * {@code ArrayList}, and a primitive type covers its boxed values. An adapter for the exact class of a value wins
     * over one for a supertype; between supertypes the first one set wins.
     *
     * @param type    the type of the property
     * @param adapter the adapter writing it
     * @param <T>     the type
     * @return the copy
     */
    public <T> JacksonMapping withAdapter(Class<T> type, Adapter<? super T> adapter) {
        Map<Class<?>, Adapter<?>> changed = new LinkedHashMap<>(adapters);
        changed.put(MethodType.methodType(type).wrap().returnType(), adapter);
        return new JacksonMapping(mapper, zone, changed);
    }

    /**
     * Supplies the properties of an object as named parameters of a query:
     * <pre>{@code
     * query.query("INSERT INTO account(id, user_name) VALUES (:id, :user_name)")
     *         .single(Call.of().bind(mapping.parameters(account)))
     *         .insert();
     * }</pre>
     * A property fills the parameter with its name, ignoring case and underscores, as the properties Jackson writes for
     * the object: getters, fields and their {@code @JsonProperty} names. A {@link Map} supplies its entries. Properties
     * the query does not use are skipped, and an explicit bind of the same name wins. Values are written:
     * <ul>
     *     <li>with the converter of {@link de.chojo.sadu.queries.converter.SaduConverter}, else the adapter set with
     *     {@link #withAdapter(Class, Adapter)};</li>
     *     <li>instants, offset and zoned values in the zone of this mapping; local dates and times as they are, with
     *     {@code setObject}, so the zone of the JVM does not shift them;</li>
     *     <li>enums by name; strings, numbers, booleans and byte arrays with their standard adapters;</li>
     *     <li>other objects, maps, collections and arrays as JSON text; PostgreSQL needs a cast such as
     *     {@code CAST(:meta AS jsonb)} for a JSON column;</li>
     *     <li>anything else, such as a UUID, with {@code setObject}.</li>
     * </ul>
     *
     * @param object the object
     * @return the parameter source
     */
    public ParameterSource parameters(Object object) {
        return JacksonParameters.of(object, mapper, zone, adapters);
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
