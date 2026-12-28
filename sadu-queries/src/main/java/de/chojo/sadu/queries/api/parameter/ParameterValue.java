/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.api.parameter;

import de.chojo.sadu.queries.api.call.adapter.Adapter;
import org.jetbrains.annotations.Nullable;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;

/**
 * A value for a parameter, ready to be set on a statement.
 */
@FunctionalInterface
public interface ParameterValue {
    /**
     * Sets the value at an index of a statement.
     *
     * @param stmt  the statement
     * @param index the parameter index
     * @throws SQLException when the driver refuses the value
     */
    void apply(PreparedStatement stmt, int index) throws SQLException;

    /**
     * Creates a value written with an adapter. A null value is set as null of the adapter's SQL type.
     *
     * @param value   the value
     * @param adapter the adapter writing it
     * @param <T>     the type of the value
     * @return the parameter value
     */
    static <T> ParameterValue of(@Nullable T value, Adapter<T> adapter) {
        if (value == null) return (stmt, index) -> stmt.setNull(index, adapter.type());
        return (stmt, index) -> adapter.apply(stmt, index, value);
    }

    /**
     * Creates a value the driver writes as it sees fit, with {@link PreparedStatement#setObject(int, Object)}. A null
     * value is set as null without a type.
     *
     * @param value the value
     * @return the parameter value
     */
    static ParameterValue ofObject(@Nullable Object value) {
        if (value == null) return (stmt, index) -> stmt.setNull(index, Types.NULL);
        return (stmt, index) -> stmt.setObject(index, value);
    }
}
