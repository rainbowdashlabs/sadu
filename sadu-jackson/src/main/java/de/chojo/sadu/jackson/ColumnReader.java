/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import de.chojo.sadu.mapper.wrapper.Row;

import java.sql.SQLException;

/**
 * Reads the value of one column for a property.
 */
@FunctionalInterface
interface ColumnReader {
    /**
     * Reads the column.
     *
     * @param row   the row
     * @param index the index of the column, starting at 1
     * @return the value; never called for a column that is null
     * @throws SQLException if the column could not be read
     */
    Object read(Row row, int index) throws SQLException;
}
