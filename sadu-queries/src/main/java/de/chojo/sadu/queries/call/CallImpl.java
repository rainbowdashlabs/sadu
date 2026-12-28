/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.call;

import de.chojo.sadu.core.exceptions.ThrowingBiConsumer;
import de.chojo.sadu.core.types.SqlType;
import de.chojo.sadu.queries.api.call.Call;
import de.chojo.sadu.queries.api.call.adapter.Adapter;
import de.chojo.sadu.queries.api.call.calls.Calls;
import de.chojo.sadu.queries.api.parameter.BaseParameter;
import de.chojo.sadu.queries.api.parameter.ParameterSource;
import de.chojo.sadu.queries.api.parameter.ParameterValue;
import de.chojo.sadu.queries.call.adapter.StandardAdapter;
import de.chojo.sadu.queries.calls.BatchCall;
import de.chojo.sadu.queries.calls.SingletonCall;
import de.chojo.sadu.queries.exception.Check;
import de.chojo.sadu.queries.parameter.IndexParameter;
import de.chojo.sadu.queries.parameter.TokenParameter;
import de.chojo.sadu.queries.query.TokenizedQuery;

import java.math.BigDecimal;
import java.net.URL;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Ref;
import java.sql.RowId;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A call is a subelement of a {@link Calls}. It represents a single query call of any kind.
 */
public final class CallImpl implements Call {
    private final List<BaseParameter> parameter = new ArrayList<>();
    private final List<ParameterSource> sources = new ArrayList<>();
    private int index = 1;

    public CallImpl() {}

    private int nextIndex() {
        return index++;
    }

    private Call addToken(String token, ThrowingBiConsumer<PreparedStatement, Integer, SQLException> apply) {
        parameter.add(new TokenParameter(token, apply));
        return this;
    }

    private Call addToken(ThrowingBiConsumer<PreparedStatement, Integer, SQLException> apply) {
        parameter.add(new IndexParameter(nextIndex(), apply));
        return this;
    }

    private ThrowingBiConsumer<PreparedStatement, Integer, SQLException> nullSave(
            Object value, ThrowingBiConsumer<PreparedStatement, Integer, SQLException> apply, int type) {
        if (value == null) return (stmt, index) -> stmt.setNull(index, type);
        return apply;
    }

    @Override
    public Call bind(String value) {
        return bind(value, StandardAdapter.STRING);
    }

    @Override
    public Call bind(String token, String value) {
        return bind(token, value, StandardAdapter.STRING);
    }

    @Override
    public Call bind(Enum<?> value) {
        return bind(value, StandardAdapter.ENUM);
    }

    @Override
    public Call bind(String token, Enum<?> value) {
        return bind(token, value, StandardAdapter.ENUM);
    }

    @Override
    public Call bind(Short value) {
        return bind(value, StandardAdapter.SHORT);
    }

    @Override
    public Call bind(String token, Short value) {
        return bind(token, value, StandardAdapter.SHORT);
    }

    @Override
    public Call bind(Integer value) {
        return bind(value, StandardAdapter.INTEGER);
    }

    @Override
    public Call bind(String token, Integer value) {
        return bind(token, value, StandardAdapter.INTEGER);
    }

    @Override
    public Call bind(Boolean value) {
        return bind(value, StandardAdapter.BOOLEAN);
    }

    @Override
    public Call bind(String token, Boolean value) {
        return bind(token, value, StandardAdapter.BOOLEAN);
    }

    @Override
    public Call bind(Byte value) {
        return bind(value, StandardAdapter.BYTE);
    }

    @Override
    public Call bind(String token, Byte value) {
        return bind(token, value, StandardAdapter.BYTE);
    }

    @Override
    public Call bind(byte[] value) {
        return bind(value, StandardAdapter.BYTE_ARRAY);
    }

    @Override
    public Call bind(String token, byte[] value) {
        return bind(token, value, StandardAdapter.BYTE_ARRAY);
    }

    @Override
    public Call bind(Date value) {
        return bind(value, StandardAdapter.DATE);
    }

    @Override
    public Call bind(String token, Date value) {
        return bind(token, value, StandardAdapter.DATE);
    }

    @Override
    public Call bind(Long value) {
        return bind(value, StandardAdapter.LONG);
    }

    @Override
    public Call bind(String token, Long value) {
        return bind(token, value, StandardAdapter.LONG);
    }

    @Override
    public Call bind(Double value) {
        return bind(value, StandardAdapter.DOUBLE);
    }

    @Override
    public Call bind(String token, Double value) {
        return bind(token, value, StandardAdapter.DOUBLE);
    }

    @Override
    public Call bind(BigDecimal value) {
        return bind(value, StandardAdapter.BIG_DECIMAL);
    }

    @Override
    public Call bind(String token, BigDecimal value) {
        return bind(token, value, StandardAdapter.BIG_DECIMAL);
    }

    @Override
    public Call bind(Float value) {
        return bind(value, StandardAdapter.FLOAT);
    }

    @Override
    public Call bind(String token, Float value) {
        return bind(token, value, StandardAdapter.FLOAT);
    }

    @Override
    public Call bind(LocalDate value) {
        return bind(value, StandardAdapter.LOCAL_DATE);
    }

    @Override
    public Call bind(String token, LocalDate value) {
        return bind(token, value, StandardAdapter.LOCAL_DATE);
    }

    @Override
    public Call bind(Time value) {
        return bind(value, StandardAdapter.TIME);
    }

    @Override
    public Call bind(String token, Time value) {
        return bind(token, value, StandardAdapter.TIME);
    }

    @Override
    public Call bind(LocalTime value) {
        return bind(value, StandardAdapter.LOCAL_TIME);
    }

    @Override
    public Call bind(String token, LocalTime value) {
        return bind(token, value, StandardAdapter.LOCAL_TIME);
    }

    @Override
    public Call bind(Timestamp value) {
        return bind(value, StandardAdapter.TIMESTAMP);
    }

    @Override
    public Call bind(String token, Timestamp value) {
        return bind(token, value, StandardAdapter.TIMESTAMP);
    }

    @Override
    public Call bind(LocalDateTime value) {
        return bind(value, StandardAdapter.LOCAL_DATE_TIME);
    }

    @Override
    public Call bind(String token, LocalDateTime value) {
        return bind(token, value, StandardAdapter.LOCAL_DATE_TIME);
    }

    @Override
    public Call bind(ZonedDateTime value) {
        return bind(value, StandardAdapter.ZONED_DATE_TIME);
    }

    @Override
    public Call bind(String token, ZonedDateTime value) {
        return bind(token, value, StandardAdapter.ZONED_DATE_TIME);
    }

    @Override
    public Call bind(OffsetDateTime value) {
        return bind(value, StandardAdapter.OFFSET_DATE_TIME);
    }

    @Override
    public Call bind(String token, OffsetDateTime value) {
        return bind(token, value, StandardAdapter.OFFSET_DATE_TIME);
    }

    @Override
    public Call bind(OffsetTime value) {
        return bind(value, StandardAdapter.OFFSET_TIME);
    }

    @Override
    public Call bind(String token, OffsetTime value) {
        return bind(token, value, StandardAdapter.OFFSET_TIME);
    }

    @Override
    public Call bind(Ref value) {
        return bind(value, StandardAdapter.REF);
    }

    @Override
    public Call bind(String token, Ref value) {
        return bind(token, value, StandardAdapter.REF);
    }

    @Override
    public Call bind(Blob value) {
        return bind(value, StandardAdapter.BLOB);
    }

    @Override
    public Call bind(String token, Blob value) {
        return bind(token, value, StandardAdapter.BLOB);
    }

    @Override
    public Call bind(Clob value) {
        return bind(value, StandardAdapter.CLOB);
    }

    @Override
    public Call bind(String token, Clob value) {
        return bind(token, value, StandardAdapter.CLOB);
    }

    @Override
    public Call bind(URL value) {
        return bind(value, StandardAdapter.URL);
    }

    @Override
    public Call bind(String token, URL value) {
        return bind(token, value, StandardAdapter.URL);
    }

    @Override
    public Call bind(RowId value) {
        return bind(value, StandardAdapter.ROW_ID);
    }

    @Override
    public Call bind(String token, RowId value) {
        return bind(token, value, StandardAdapter.ROW_ID);
    }

    @Override
    public Call bind(Collection<?> value, SqlType type) {
        return bind(value, StandardAdapter.forCollection(value, type));
    }

    @Override
    public Call bind(String token, Collection<?> value, SqlType type) {
        return bind(token, value, StandardAdapter.forCollection(value, type));
    }

    @Override
    public Call bind(Object[] value, SqlType type) {
        return bind(value, StandardAdapter.forArray(value, type));
    }

    @Override
    public Call bind(String token, Object[] value, SqlType type) {
        return bind(token, value, StandardAdapter.forArray(value, type));
    }

    @Override
    public <T> Call bind(String token, T value, Adapter<T> adapter) {
        return addToken(token, nullSave(value, (stmt, index) -> adapter.apply(stmt, index, value), adapter.type()));
    }

    @Override
    public <T> Call bind(T value, Adapter<T> adapter) {
        return addToken(nullSave(value, (stmt, index) -> adapter.apply(stmt, index, value), adapter.type()));
    }

    @Override
    public Call bind(ParameterSource source) {
        sources.add(source);
        return this;
    }

    public void apply(TokenizedQuery query, PreparedStatement stmt) throws SQLException {
        int indexCount = 0;
        var tokens = query.getNamedTokens();
        for (var param : parameter) {
            param.apply(query, stmt);
            if (param instanceof IndexParameter) indexCount++;
            if (param instanceof TokenParameter token) tokens.remove(token.token());
        }
        Check.assertIndexFilled(indexCount, query);
        applySources(query, stmt, tokens);
        Check.missingToken(tokens, query);
    }

    private void applySources(TokenizedQuery query, PreparedStatement stmt, Set<String> tokens) throws SQLException {
        if (sources.isEmpty()) return;
        for (var iterator = tokens.iterator(); iterator.hasNext(); ) {
            String token = iterator.next();
            var value = supplied(token.substring(1));
            if (value.isEmpty()) continue;
            for (int index : query.getNamedTokenIndex(token)) {
                value.get().apply(stmt, index);
            }
            iterator.remove();
        }
    }

    private Optional<ParameterValue> supplied(String name) {
        for (ParameterSource source : sources) {
            var value = source.value(name);
            if (value.isPresent()) return value;
        }
        return Optional.empty();
    }

    /**
     * Returns a SingletonCall object for the current Call instance.
     * This allows executing the query with a single set of arguments.
     *
     * @return A SingletonCall object
     */
    @Override
    public SingletonCall asSingleCall() {
        return new SingletonCall(this);
    }

    /**
     * Converts the current Call object into a BatchCall object.
     *
     * @return a new instance of the BatchCall class with the current Call object added to it.
     */
    @Override
    public BatchCall asBatchCall() {
        return new BatchCall(List.of(this));
    }
}
