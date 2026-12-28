/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import de.chojo.sadu.datasource.DataSourceCreator;
import de.chojo.sadu.mapper.rowmapper.RowMapper;
import de.chojo.sadu.mysql.databases.MySql;
import de.chojo.sadu.mysql.mapper.MySqlMapper;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Runs the server in +05:00 and forces the session of the driver to UTC, as the documentation recommends.
 */
class MySqlJacksonMappingTest extends JacksonMappingContract {
    private GenericContainer<?> container;

    @Override
    DataSource start() {
        container = new GenericContainer<>(DockerImageName.parse("mysql:latest"))
                .withExposedPorts(3306)
                .withEnv("MYSQL_ROOT_PASSWORD", "root")
                .withEnv("MYSQL_DATABASE", "test")
                .withCommand("--default-time-zone=+05:00")
                .waitingFor(Wait.forLogMessage(".*ready for connections.*port: 3306.*", 2))
                .withStartupAttempts(3);
        container.start();
        return DataSourceCreator.create(MySql.get())
                .configure(c -> c.host(container.getHost())
                        .port(container.getFirstMappedPort())
                        .database("test")
                        .addParameter("connectionTimeZone", "UTC")
                        .addParameter("forceConnectionTimeZoneToSession", true))
                .create()
                .usingUsername("root")
                .usingPassword("root")
                .build();
    }

    @Override
    void stop() {
        container.close();
    }

    @Override
    List<RowMapper<?>> defaultMappers() {
        return MySqlMapper.getDefaultMapper();
    }

    @Override
    String createTable() {
        return "CREATE TABLE account(id INTEGER, user_name VARCHAR(100), created_at DATETIME(6), local_created_at DATETIME(6), day DATE, at_time TIME, status VARCHAR(20), score BIGINT)";
    }

    @Test
    void readsATimestampColumnAsItsInstant() {
        query.query("CREATE TABLE IF NOT EXISTS stamped(happened TIMESTAMP(6))")
                .single()
                .update();
        query.query("DELETE FROM stamped").single().delete();
        query.query("INSERT INTO stamped(happened) VALUES (FROM_UNIXTIME(1719828930.123456))")
                .single()
                .insert();

        Stamped stamped = first("SELECT happened FROM stamped", Stamped.class).orElseThrow();

        assertEquals(Instant.parse("2024-07-01T10:15:30.123456Z"), stamped.happened());
    }

    @Test
    void readsABinaryUuidThroughTheDefaultMapper() {
        UUID id = UUID.fromString("4b7e3c1e-6f0a-4d8b-9a51-2f3c8e1d7a60");

        Identified identified = first("SELECT UNHEX(REPLACE('%s', '-', '')) AS id".formatted(id), Identified.class)
                .orElseThrow();

        assertEquals(id, identified.id());
    }

    @Test
    void parsesAJsonColumn() {
        WithMeta withMeta = first("SELECT CAST('{\"title\": \"hello\", \"pages\": 3}' AS JSON) AS meta", WithMeta.class)
                .orElseThrow();

        assertEquals(new WithMeta(new Meta("hello", 3)), withMeta);
    }

    /**
     * A row with a TIMESTAMP column.
     *
     * @param happened the timestamp
     */
    public record Stamped(Instant happened) {}

    /**
     * A row with a binary UUID.
     *
     * @param id the id
     */
    public record Identified(UUID id) {}
}
