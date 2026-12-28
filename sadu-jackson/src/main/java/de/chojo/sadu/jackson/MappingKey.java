/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import de.chojo.sadu.mapper.MapperConfig;
import de.chojo.sadu.mapper.RowMapperRegistry;

import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Identifies a mapper built for a class and the columns of a result.
 *
 * @param registry the registry asking, compared by identity, since the column mappings come from it
 * @param clazz    the class mapped to
 * @param columns  the label and type name of every column, in order
 * @param strict   whether the mapper configuration is strict
 * @param aliases  the column aliases of the mapper configuration
 */
record MappingKey(
        RowMapperRegistry registry, Class<?> clazz, List<String> columns, boolean strict, Map<String, String> aliases) {
    static MappingKey of(RowMapperRegistry registry, Class<?> clazz, ResultSetMetaData meta, MapperConfig config)
            throws SQLException {
        List<String> columns = new ArrayList<>();
        for (int index = 1; index <= meta.getColumnCount(); index++) {
            columns.add(meta.getColumnLabel(index) + ":" + meta.getColumnTypeName(index));
        }
        return new MappingKey(registry, clazz, List.copyOf(columns), config.isStrict(), Map.copyOf(config.aliases()));
    }
}
