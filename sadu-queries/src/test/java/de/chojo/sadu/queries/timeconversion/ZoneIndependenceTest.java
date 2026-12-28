/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.timeconversion;

import de.chojo.sadu.PostgresDatabase;
import de.chojo.sadu.mapper.RowMapperRegistry;
import de.chojo.sadu.mapper.reader.StandardReader;
import de.chojo.sadu.mapper.reader.ValueReader;
import de.chojo.sadu.postgresql.mapper.PostgresqlMapper;
import de.chojo.sadu.queries.api.call.Call;
import de.chojo.sadu.queries.api.call.adapter.Adapter;
import de.chojo.sadu.queries.api.configuration.QueryConfiguration;
import de.chojo.sadu.queries.call.adapter.StandardAdapter;
import de.chojo.sadu.queries.converter.StandardValueConverter;
import de.chojo.sadu.queries.converter.ValueConverter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Calendar;
import java.util.TimeZone;

import static de.chojo.sadu.PostgresDatabase.createContainer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZoneIndependenceTest {
    private static final ZoneId WRITE_ZONE = ZoneId.of("Europe/Berlin");
    private static final ZoneId READ_ZONE = ZoneId.of("Pacific/Chatham");
    private static final Instant VALUE = Instant.parse("2024-07-01T10:15:30.123456Z");

    private TimeZone original;
    private QueryConfiguration query;
    private PostgresDatabase.Database db;

    @ParameterizedTest
    @ValueSource(strings = {"as_timestamp", "as_timestamp_tz"})
    void anInstantStaysTheSameAcrossJvmZones(String column) {
        Instant read = writeAndRead(
                column, VALUE, StandardAdapter.INSTANT_AS_TIMESTAMP, StandardReader.INSTANT_FROM_TIMESTAMP);

        assertEquals(VALUE, read);
    }

    @ParameterizedTest
    @ValueSource(strings = {"as_timestamp", "as_timestamp_tz"})
    void anOffsetDateTimeKeepsItsInstantAndComesBackInUtc(String column) {
        OffsetDateTime value = VALUE.atOffset(ZoneOffset.ofHours(5));

        OffsetDateTime read =
                writeAndRead(column, value, StandardAdapter.OFFSET_DATE_TIME, StandardReader.OFFSET_DATE_TIME);

        assertTrue(value.isEqual(read));
        assertEquals(ZoneOffset.UTC, read.getOffset());
    }

    @ParameterizedTest
    @ValueSource(strings = {"as_timestamp", "as_timestamp_tz"})
    void aZonedDateTimeKeepsItsInstant(String column) {
        ZonedDateTime value = VALUE.atZone(ZoneId.of("America/New_York"));

        ZonedDateTime read =
                writeAndRead(column, value, StandardAdapter.ZONED_DATE_TIME, StandardReader.ZONED_DATE_TIME);

        assertTrue(value.isEqual(read));
        assertEquals(ZoneOffset.UTC, read.getZone());
    }

    @Test
    void theZoneConvertersStoreTheWallClockOfTheirZone() {
        ZoneId tokyo = ZoneId.of("Asia/Tokyo");
        OffsetDateTime offset = VALUE.atOffset(ZoneOffset.ofHours(-3));
        ZonedDateTime zoned = VALUE.atZone(ZoneId.of("America/New_York"));
        OffsetTime time = OffsetTime.parse("10:15:30+02:00");

        assertEquals(VALUE, writeAndRead("as_timestamp", VALUE, StandardValueConverter.instant(tokyo)));
        assertEquals("2024-07-01 19:15:30.123456", storedText("as_timestamp"));
        clear();

        OffsetDateTime readOffset = writeAndRead("as_timestamp", offset, StandardValueConverter.offsetDateTime(tokyo));
        assertTrue(offset.isEqual(readOffset));
        assertEquals(ZoneOffset.ofHours(9), readOffset.getOffset());
        clear();

        ZonedDateTime readZoned = writeAndRead("as_timestamp", zoned, StandardValueConverter.zonedDateTime(tokyo));
        assertTrue(zoned.isEqual(readZoned));
        assertEquals(tokyo, readZoned.getZone());
        clear();

        OffsetTime readTime = writeAndRead("as_time", time, StandardValueConverter.offsetTime(ZoneOffset.ofHours(9)));
        assertEquals(OffsetTime.parse("17:15:30+09:00"), readTime);
        assertEquals("17:15:30", storedText("as_time"));
    }

    @Test
    void anOffsetTimeWithACalendarKeepsItsInstant() {
        OffsetTime value = OffsetTime.parse("10:15:30+02:00");
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone(ZoneOffset.ofHours(5)));

        OffsetTime read = writeAndRead("as_time", value, StandardValueConverter.offsetTime(calendar));

        assertEquals(OffsetTime.parse("13:15:30+05:00"), read);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Europe/Berlin", "Asia/Tokyo"})
    void aReaderInAZoneTakesTheWallClockOfATimestampWithoutZoneInThatZone(String zone) {
        ZoneId zoneId = ZoneId.of(zone);
        query.query("INSERT INTO time_test(as_timestamp) VALUES ('2024-07-01 12:00:00')")
                .single()
                .insert();

        Instant read = query.query("SELECT as_timestamp FROM time_test")
                .single()
                .map(row -> row.get(1, StandardReader.instant(zoneId)))
                .first()
                .orElseThrow();

        assertEquals(LocalDateTime.parse("2024-07-01T12:00:00").atZone(zoneId).toInstant(), read);
    }

    @Test
    void aTimestampWithoutZoneStoresTheWallClockInUtc() {
        TimeZone.setDefault(TimeZone.getTimeZone(WRITE_ZONE));
        query.query("INSERT INTO time_test(as_timestamp) VALUES (?)")
                .single(Call.of().bind(VALUE, StandardAdapter.INSTANT_AS_TIMESTAMP))
                .insert();

        assertEquals("2024-07-01 10:15:30.123456", storedText("as_timestamp"));
    }

    @Test
    void anOffsetTimeKeepsItsTimeOfDayAcrossJvmZones() {
        OffsetTime value = OffsetTime.parse("10:15:30+02:00");

        OffsetTime read = writeAndRead("as_time", value, StandardAdapter.OFFSET_TIME, StandardReader.OFFSET_TIME);

        assertEquals(OffsetTime.parse("08:15:30Z"), read);
    }

    @Test
    void anOffsetTimeWrapsAroundMidnightInUtc() {
        OffsetTime value = OffsetTime.parse("00:30:00+02:00");

        OffsetTime read = writeAndRead("as_time", value, StandardAdapter.OFFSET_TIME, StandardReader.OFFSET_TIME);

        assertEquals(OffsetTime.parse("22:30:00Z"), read);
    }

    private <T> T writeAndRead(String column, T value, ValueConverter<T, ?> converter) {
        return writeAndRead(column, value, converter, converter);
    }

    private String storedText(String column) {
        return query.query("SELECT %s::TEXT FROM time_test".formatted(column))
                .single()
                .map(row -> row.getString(1))
                .first()
                .orElseThrow();
    }

    private void clear() {
        query.query("DELETE FROM time_test").single().delete();
    }

    private <T> T writeAndRead(String column, T value, Adapter<T> adapter, ValueReader<T, ?> reader) {
        TimeZone.setDefault(TimeZone.getTimeZone(WRITE_ZONE));
        query.query("INSERT INTO time_test(%s) VALUES (?)".formatted(column))
                .single(Call.of().bind(value, adapter))
                .insert();
        TimeZone.setDefault(TimeZone.getTimeZone(READ_ZONE));
        return query.query("SELECT %s FROM time_test".formatted(column))
                .single()
                .map(row -> row.get(1, reader))
                .first()
                .orElseThrow();
    }

    @BeforeEach
    void before() throws IOException, SQLException {
        original = TimeZone.getDefault();
        db = createContainer("postgres", "postgres");
        query = QueryConfiguration.builder(db.dataSource())
                .setRowMapperRegistry(new RowMapperRegistry().register(PostgresqlMapper.getDefaultMapper()))
                .build();
    }

    @AfterEach
    void after() {
        TimeZone.setDefault(original);
        db.close();
    }
}
