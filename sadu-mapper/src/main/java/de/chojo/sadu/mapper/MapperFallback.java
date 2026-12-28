/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.mapper;

import de.chojo.sadu.mapper.rowmapper.RowMapper;

import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Creates a mapper for a class that has neither a registered mapper nor a
 * {@link de.chojo.sadu.mapper.annotation.MappingProvider}.
 * <p>
 * Set on a {@link RowMapperRegistry} with {@link RowMapperRegistry#fallback(MapperFallback)}. The registry does not
 * store the mappers it returns; a fallback that builds mappers expensively caches them itself.
 */
@FunctionalInterface
public interface MapperFallback {
    /**
     * Creates a mapper for a class and the columns of a result.
     *
     * @param clazz    the class to map to
     * @param meta     the columns of the result
     * @param config   the mapper configuration of the query
     * @param registry the registry asking, to look up mappers for single columns
     * @param <T>      the type to map to
     * @return the mapper, or empty if the fallback cannot map the class
     * @throws SQLException if the columns could not be read
     */
    <T> Optional<RowMapper<T>> mapper(
            Class<T> clazz, ResultSetMetaData meta, MapperConfig config, RowMapperRegistry registry)
            throws SQLException;
}
