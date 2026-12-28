/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.call;

import de.chojo.sadu.queries.api.call.Call;
import de.chojo.sadu.queries.api.parameter.ParameterSource;
import de.chojo.sadu.queries.api.parameter.ParameterValue;
import de.chojo.sadu.queries.call.adapter.StandardAdapter;
import de.chojo.sadu.queries.exception.IllegalQueryParameterException;
import de.chojo.sadu.queries.query.TokenizedQuery;
import org.junit.jupiter.api.Test;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class ParameterSourceTest {
    private final PreparedStatement stmt = mock(PreparedStatement.class);

    private static ParameterSource source(Map<String, String> values) {
        return name ->
                Optional.ofNullable(values.get(name)).map(value -> ParameterValue.of(value, StandardAdapter.STRING));
    }

    private void apply(String sql, Call call) throws SQLException {
        ((CallImpl) call).apply(TokenizedQuery.create(sql), stmt);
    }

    @Test
    void theFirstSourceThatSuppliesANameWins() throws SQLException {
        apply(
                "SELECT :a, :b",
                Call.of().bind(source(Map.of("a", "first"))).bind(source(Map.of("a", "second", "b", "only"))));

        verify(stmt).setString(1, "first");
        verify(stmt, never()).setString(1, "second");
        verify(stmt).setString(2, "only");
    }

    @Test
    void aNameUsedTwiceGetsTheValueAtEveryIndex() throws SQLException {
        apply("SELECT :a WHERE x = :a", Call.of().bind(source(Map.of("a", "both"))));

        verify(stmt).setString(1, "both");
        verify(stmt).setString(2, "both");
    }

    @Test
    void anExplicitBindWinsBeforeAndAfterTheSource() throws SQLException {
        apply("SELECT :a", Call.of().bind("a", "explicit").bind(source(Map.of("a", "source"))));
        apply("SELECT :b", Call.of().bind(source(Map.of("b", "source"))).bind("b", "explicit"));

        verify(stmt, never()).setString(1, "source");
    }

    @Test
    void indexParametersAreFilledNextToASource() throws SQLException {
        apply("SELECT ?, :a", Call.of().bind("index").bind(source(Map.of("a", "named"))));

        verify(stmt).setString(1, "index");
        verify(stmt).setString(2, "named");
    }

    @Test
    void aNameNoSourceSuppliesFails() {
        assertThrows(
                IllegalQueryParameterException.class,
                () -> apply("SELECT :a, :b", Call.of().bind(source(Map.of("a", "only")))));
    }

    @Test
    void aNullValueIsSetAsNullOfTheAdapterType() throws SQLException {
        apply("SELECT :a", Call.of().bind(name -> Optional.of(ParameterValue.of(null, StandardAdapter.INTEGER))));

        verify(stmt).setNull(1, Types.INTEGER);
    }
}
