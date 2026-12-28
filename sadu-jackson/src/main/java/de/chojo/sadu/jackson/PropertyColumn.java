/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import de.chojo.sadu.mapper.MapperConfig;
import tools.jackson.databind.deser.SettableBeanProperty;

import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A property of the target class, the column that fills it, and how that column is read.
 *
 * @param name   the name of the property, as Jackson knows it
 * @param index  the index of the column, starting at 1
 * @param label  the label of the column
 * @param reader how the column is read
 */
record PropertyColumn(String name, int index, String label, ColumnReader reader) {
    /**
     * Matches the properties of a class to the columns of a result. A column fills a property when its label equals
     * the property name, or the alias the mapper configuration sets for it. An exact match is taken first, then one
     * that ignores case and underscores; alias keys are compared the same way, so {@code created_at} and
     * {@code createdAt} name the same property.
     *
     * @param properties the properties
     * @param meta       the columns
     * @param config     the mapper configuration
     * @param readers    the readers for the column types
     * @return the matched properties, or empty if no column fits a property, or if the configuration is strict and a
     *         property or column is left without a partner
     * @throws SQLException if the columns could not be read
     */
    static Optional<List<PropertyColumn>> match(
            List<SettableBeanProperty> properties, ResultSetMetaData meta, MapperConfig config, ColumnReaders readers)
            throws SQLException {
        Map<String, String> aliases = new HashMap<>();
        config.aliases().forEach((property, column) -> aliases.put(normalize(property), column));
        List<PropertyColumn> matched = new ArrayList<>();
        Set<Integer> used = new HashSet<>();
        for (SettableBeanProperty property : properties) {
            String wanted = aliases.getOrDefault(normalize(property.getName()), property.getName());
            int index = columnIndex(meta, wanted);
            if (index < 0) continue;
            ColumnReader reader = readers.forType(property.getType(), meta.getColumnTypeName(index));
            matched.add(new PropertyColumn(property.getName(), index, meta.getColumnLabel(index), reader));
            used.add(index);
        }
        if (matched.isEmpty()) return Optional.empty();
        if (config.isStrict() && (matched.size() != properties.size() || used.size() != meta.getColumnCount())) {
            return Optional.empty();
        }
        return Optional.of(List.copyOf(matched));
    }

    private static int columnIndex(ResultSetMetaData meta, String wanted) throws SQLException {
        for (int index = 1; index <= meta.getColumnCount(); index++) {
            if (meta.getColumnLabel(index).equals(wanted)) return index;
        }
        String normalized = normalize(wanted);
        for (int index = 1; index <= meta.getColumnCount(); index++) {
            if (normalize(meta.getColumnLabel(index)).equals(normalized)) return index;
        }
        return -1;
    }

    private static String normalize(String name) {
        return name.replace("_", "").toLowerCase(Locale.ROOT);
    }
}
