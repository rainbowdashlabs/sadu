/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import de.chojo.sadu.datasource.DataSourceCreator;
import de.chojo.sadu.mapper.rowmapper.RowMapper;
import de.chojo.sadu.postgresql.databases.PostgreSql;
import de.chojo.sadu.postgresql.mapper.PostgresqlMapper;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PostgresJacksonMappingTest extends JacksonMappingContract {
    private GenericContainer<?> container;

    @Override
    DataSource start() {
        container = new GenericContainer<>(DockerImageName.parse("postgres:latest"))
                .withExposedPorts(5432)
                .withEnv("POSTGRES_USER", "postgres")
                .withEnv("POSTGRES_PASSWORD", "postgres")
                .withCommand("postgres", "-c", "timezone=Asia/Kolkata")
                .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*", 2))
                .withStartupAttempts(3);
        container.start();
        return DataSourceCreator.create(PostgreSql.get())
                .configure(c -> c.host(container.getHost()).port(container.getFirstMappedPort()))
                .create()
                .usingUsername("postgres")
                .usingPassword("postgres")
                .build();
    }

    @Override
    void stop() {
        container.close();
    }

    @Override
    List<RowMapper<?>> defaultMappers() {
        return PostgresqlMapper.getDefaultMapper();
    }

    @Override
    String createTable() {
        return "CREATE TABLE account(id INTEGER, user_name TEXT, created_at TIMESTAMP, local_created_at TIMESTAMP, day DATE, at_time TIME, status TEXT, score BIGINT)";
    }

    @Test
    void readsATimestampWithZoneAsItsInstantInTheZoneOfTheMapping() {
        Event event = first(
                        "SELECT '2024-07-01 12:15:30.123+02'::TIMESTAMPTZ AS happened_at, '2024-07-01 12:15:30.123+02'::TIMESTAMPTZ AS happened",
                        Event.class)
                .orElseThrow();

        assertEquals(OffsetDateTime.parse("2024-07-01T10:15:30.123Z"), event.happenedAt());
        assertEquals(ZoneOffset.UTC, event.happenedAt().getOffset());
        assertEquals(Instant.parse("2024-07-01T10:15:30.123Z"), event.happened());
    }

    @Test
    void readsUuidsJsonAndArrays() {
        UUID id = UUID.fromString("4b7e3c1e-6f0a-4d8b-9a51-2f3c8e1d7a60");

        Document document = first(
                        "SELECT '%s'::UUID AS id, '{\"title\": \"hello\", \"pages\": 3}'::JSONB AS meta, ARRAY['a', 'b'] AS tags, '{\"raw\": true}'::JSONB AS raw"
                                .formatted(id),
                        Document.class)
                .orElseThrow();

        assertEquals(new Document(id, new Document.Meta("hello", 3), List.of("a", "b"), "{\"raw\": true}"), document);
    }

    @Test
    void readsAPostgresEnumIntoAJavaEnum() {
        query.query("DROP TYPE IF EXISTS account_status").single().update();
        query.query("CREATE TYPE account_status AS ENUM ('ACTIVE', 'BLOCKED')")
                .single()
                .update();

        WithStatus status = first("SELECT 'BLOCKED'::account_status AS status", WithStatus.class)
                .orElseThrow();

        assertEquals(new WithStatus(Account.Status.BLOCKED), status);
    }

    @Test
    void keepsAWallClockInADaylightSavingGap() {
        query = configure(mapping.withZone(ZoneId.of("Europe/Berlin")));

        Account account = first("SELECT 1 AS id, '2024-03-31 02:30:00'::TIMESTAMP AS local_created_at", Account.class)
                .orElseThrow();

        assertEquals(LocalDateTime.parse("2024-03-31T02:30:00"), account.localCreatedAt());
    }

    /**
     * A row with an enum.
     *
     * @param status the status
     */
    public record WithStatus(Account.Status status) {}

    /**
     * A row with two timestamps with zone.
     *
     * @param happenedAt the timestamp as an offset date time
     * @param happened   the timestamp as an instant
     */
    public record Event(OffsetDateTime happenedAt, Instant happened) {}

    /**
     * A row with a UUID, a JSON object, an array and a JSON value kept as text.
     *
     * @param id   the id
     * @param meta the JSON object
     * @param tags the array
     * @param raw  the JSON kept as text
     */
    public record Document(UUID id, Meta meta, List<String> tags, String raw) {
        /**
         * The JSON object.
         *
         * @param title the title
         * @param pages the page count
         */
        public record Meta(String title, int pages) {}
    }
}
