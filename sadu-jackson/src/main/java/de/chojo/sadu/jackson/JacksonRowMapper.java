/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import de.chojo.sadu.mapper.exceptions.MappingException;
import de.chojo.sadu.mapper.rowmapper.RowMapper;
import de.chojo.sadu.mapper.wrapper.Row;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.SQLException;
import java.util.List;

/**
 * Builds objects of a class from rows with a fixed set of columns.
 * <p>
 * The values of a row are collected in a tree. Strings, numbers, booleans and JSON keep their own node types; every
 * other value, such as an instant or a UUID, is put in as an embedded object, so Jackson receives the value itself
 * instead of a text form of it.
 *
 * @param <T> the class
 */
final class JacksonRowMapper<T> {
    private final Class<T> clazz;
    private final ObjectMapper mapper;
    private final List<PropertyColumn> columns;

    JacksonRowMapper(Class<T> clazz, ObjectMapper mapper, List<PropertyColumn> columns) {
        this.clazz = clazz;
        this.mapper = mapper;
        this.columns = columns;
    }

    RowMapper<T> rowMapper() {
        return RowMapper.forClass(clazz)
                .mapper(this::map)
                .addColumns(columns.stream().map(PropertyColumn::label).toArray(String[]::new))
                .build();
    }

    private T map(Row row) throws SQLException {
        ObjectNode node = mapper.createObjectNode();
        for (PropertyColumn column : columns) {
            put(node, column.name(), read(row, column));
        }
        try {
            return mapper.treeToValue(node, clazz);
        } catch (JacksonException e) {
            MappingException exception =
                    new MappingException("Could not map a row to %s: %s".formatted(clazz.getName(), e.getMessage()));
            exception.initCause(e);
            throw exception;
        }
    }

    private Object read(Row row, PropertyColumn column) throws SQLException {
        try {
            if (row.getObject(column.index()) == null) return null;
            return column.reader().read(row, column.index());
        } catch (RuntimeException | SQLException e) {
            MappingException exception = new MappingException("Could not read column %s for property %s of %s: %s"
                    .formatted(column.label(), column.name(), clazz.getName(), e.getMessage()));
            exception.initCause(e);
            throw exception;
        }
    }

    private void put(ObjectNode node, String name, Object value) {
        switch (value) {
            case null -> node.putNull(name);
            case String text -> node.put(name, text);
            case Boolean bool -> node.put(name, bool);
            case Integer number -> node.put(name, number);
            case Long number -> node.put(name, number);
            case Short number -> node.put(name, number);
            case Double number -> node.put(name, number);
            case Float number -> node.put(name, number);
            case BigDecimal number -> node.put(name, number);
            case BigInteger number -> node.put(name, number);
            case byte[] bytes -> node.put(name, bytes);
            case JsonNode json -> node.set(name, json);
            case List<?> list -> node.set(name, mapper.valueToTree(list));
            default -> node.putPOJO(name, value);
        }
    }
}
