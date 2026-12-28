/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.mapper.rowmapper;

import de.chojo.sadu.mapper.wrapper.Row;

import java.sql.SQLException;

/**
 * Maps a single column of a row to a value.
 *
 * @param <T> the type of the value
 */
@FunctionalInterface
public interface ColumnMapping<T> {
    /**
     * Maps the column at an index.
     *
     * @param row   the row
     * @param index the index of the column, starting at 1
     * @return the value, or null if the column is null
     * @throws SQLException if the column could not be read
     */
    T map(Row row, int index) throws SQLException;
}
