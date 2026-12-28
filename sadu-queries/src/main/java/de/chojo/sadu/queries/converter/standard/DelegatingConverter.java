/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.converter.standard;

import de.chojo.sadu.core.exceptions.ThrowingBiFunction;
import de.chojo.sadu.mapper.wrapper.Row;
import de.chojo.sadu.queries.api.call.adapter.AdapterMapping;
import de.chojo.sadu.queries.converter.ValueConverter;
import org.jetbrains.annotations.NotNull;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.function.Function;

/**
 * A converter class that works like another converter, so a converter held in a constant can be named in
 * {@link de.chojo.sadu.queries.converter.SaduConverter}. Own converter classes extend it the same way.
 *
 * @param <T> the Java type
 * @param <V> the type stored in the database
 */
public abstract class DelegatingConverter<T, V> implements ValueConverter<T, V> {
    private final ValueConverter<T, V> delegate;

    /**
     * Creates a converter class that works like the given converter.
     *
     * @param delegate the converter
     */
    protected DelegatingConverter(ValueConverter<T, V> delegate) {
        this.delegate = delegate;
    }

    @Override
    public Function<@NotNull V, T> reader() {
        return delegate.reader();
    }

    @Override
    public ThrowingBiFunction<Row, String, V, SQLException> namedReader() {
        return delegate.namedReader();
    }

    @Override
    public ThrowingBiFunction<Row, Integer, V, SQLException> indexedReader() {
        return delegate.indexedReader();
    }

    @Override
    public AdapterMapping<T> mapping() {
        return delegate.mapping();
    }

    @Override
    public int type() {
        return delegate.type();
    }

    @Override
    public void apply(PreparedStatement stmt, int index, T value) throws SQLException {
        delegate.apply(stmt, index, value);
    }
}
