/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import com.zaxxer.hikari.HikariDataSource;
import de.chojo.sadu.datasource.DataSourceCreator;
import de.chojo.sadu.mapper.rowmapper.RowMapper;
import de.chojo.sadu.sqlite.databases.SqLite;
import de.chojo.sadu.sqlite.jdbc.SqLiteJdbc;
import de.chojo.sadu.sqlite.mapper.SqLiteMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SqLiteJacksonMappingTest extends JacksonMappingContract {
    private HikariDataSource dataSource;

    @Override
    DataSource start() {
        dataSource = DataSourceCreator.create(SqLite.get())
                .configure(SqLiteJdbc::memory)
                .create()
                .withMaximumPoolSize(1)
                .withMinimumIdle(1)
                .build();
        return dataSource;
    }

    @Override
    void stop() {
        dataSource.close();
    }

    @Override
    String fraction() {
        return "123";
    }

    /**
     * SQLite stores a timestamp as epoch milliseconds, which have no zone, so the instant comes back unchanged.
     */
    @Override
    void assertStoredInTheZoneOfTheMapping(Instant readInUtc) {
        assertEquals(created(), readInUtc);
    }

    @Test
    @Override
    void failsTheRowForTextInANumber() {
        assertEquals(
                0,
                first("SELECT 'abc' AS id FROM account", Account.class)
                        .orElseThrow()
                        .id());
    }

    @Test
    void readsEpochMillisIntoLocalValues() {
        Account account = first(
                        "SELECT 1 AS id, 1719828930123 AS local_created_at, 1719828930123 AS day", Account.class)
                .orElseThrow();

        assertEquals(LocalDateTime.parse("2024-07-01T10:15:30.123"), account.localCreatedAt());
        assertEquals(LocalDate.parse("2024-07-01"), account.day());
    }

    @Override
    List<RowMapper<?>> defaultMappers() {
        return SqLiteMapper.getDefaultMapper();
    }

    @Override
    String createTable() {
        return "CREATE TABLE account(id INTEGER, user_name TEXT, created_at TEXT, local_created_at TEXT, day TEXT, at_time TEXT, status TEXT, score INTEGER)";
    }
}
