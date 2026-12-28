/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.mapper.reader;

import de.chojo.sadu.core.conversion.Calendars;
import de.chojo.sadu.core.conversion.UUIDConverter;
import de.chojo.sadu.mapper.wrapper.Row;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;

import java.sql.Date;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Calendar;
import java.util.UUID;

/**
 * Default implementations of {@link ValueReader}.
 */
public final class StandardReader {
    public static final ValueReader<Instant, Long> INSTANT_FROM_MILLIS =
            ValueReader.create(Instant::ofEpochMilli, StandardReader::nullableLong, StandardReader::nullableLong);
    public static final ValueReader<Instant, Long> INSTANT_FROM_SECONDS =
            ValueReader.create(Instant::ofEpochSecond, StandardReader::nullableLong, StandardReader::nullableLong);
    /**
     * Reads a timestamp as an instant. A timestamp without zone is taken as a wall clock time in UTC.
     */
    public static final ValueReader<Instant, Timestamp> INSTANT_FROM_TIMESTAMP = instant(ZoneOffset.UTC);

    public static final ValueReader<LocalDateTime, Timestamp> LOCAL_DATE_TIME =
            ValueReader.create(Timestamp::toLocalDateTime, Row::getTimestamp, Row::getTimestamp);
    /**
     * Reads a timestamp as an offset date time in UTC. A timestamp without zone is taken as a wall clock time in UTC.
     */
    public static final ValueReader<OffsetDateTime, Timestamp> OFFSET_DATE_TIME = offsetDateTime(ZoneOffset.UTC);
    /**
     * Reads a timestamp as a zoned date time in UTC. A timestamp without zone is taken as a wall clock time in UTC.
     */
    public static final ValueReader<ZonedDateTime, Timestamp> ZONED_DATE_TIME = zonedDateTime(ZoneOffset.UTC);
    /**
     * Reads a time as an offset time in UTC. A time without zone is taken as a time of day in UTC.
     */
    public static final ValueReader<OffsetTime, Time> OFFSET_TIME = offsetTime(ZoneOffset.UTC);

    public static final ValueReader<LocalDate, Date> LOCAL_DATE =
            ValueReader.create(Date::toLocalDate, Row::getDate, Row::getDate);
    public static final ValueReader<LocalTime, Time> LOCAL_TIME =
            ValueReader.create(Time::toLocalTime, Row::getTime, Row::getTime);
    public static final ValueReader<UUID, String> UUID_FROM_STRING =
            ValueReader.create(UUID::fromString, Row::getString, Row::getString);
    public static final ValueReader<UUID, byte[]> UUID_FROM_BYTES =
            ValueReader.create(UUIDConverter::convert, Row::getBytes, Row::getBytes);

    @Contract(value = "_ -> new", pure = true)
    public static @NotNull ValueReader<LocalDate, Date> localDate(Calendar calendar) {
        return ValueReader.create(
                Date::toLocalDate,
                (row, name) -> row.getDate(name, calendar),
                (row, integer) -> row.getDate(integer, calendar));
    }

    @Contract(value = "_ -> new", pure = true)
    public static @NotNull ValueReader<LocalTime, Time> localTime(Calendar calendar) {
        return ValueReader.create(
                Time::toLocalTime,
                (row, name) -> row.getTime(name, calendar),
                (row, integer) -> row.getTime(integer, calendar));
    }

    @Contract(value = "_ -> new", pure = true)
    public static @NotNull ValueReader<OffsetTime, Time> offsetTime(Calendar calendar) {
        ZoneId zone = Calendars.zone(calendar);
        return ValueReader.create(
                t -> Calendars.toOffsetTime(t, zone),
                (row, name) -> row.getTime(name, calendar),
                (row, integer) -> row.getTime(integer, calendar));
    }

    /**
     * Reads a time as an offset time in a zone. A time without zone is taken as a time of day in that zone, with the
     * offset the zone had on 1970-01-01; a fixed {@link ZoneOffset} gives the expected time of day.
     *
     * @param zone the zone
     * @return the reader
     */
    @Contract(value = "_ -> new", pure = true)
    public static @NotNull ValueReader<OffsetTime, Time> offsetTime(ZoneId zone) {
        return ValueReader.create(
                t -> Calendars.toOffsetTime(t, zone),
                (row, name) -> row.getTime(name, Calendars.of(zone)),
                (row, integer) -> row.getTime(integer, Calendars.of(zone)));
    }

    /**
     * Reads a timestamp as an instant. A timestamp without zone is taken as a wall clock time in the zone.
     *
     * @param zone the zone
     * @return the reader
     */
    @Contract(value = "_ -> new", pure = true)
    public static @NotNull ValueReader<Instant, Timestamp> instant(ZoneId zone) {
        return ValueReader.create(
                Timestamp::toInstant,
                (row, name) -> row.getTimestamp(name, Calendars.of(zone)),
                (row, integer) -> row.getTimestamp(integer, Calendars.of(zone)));
    }

    /**
     * Reads a timestamp as an offset date time in a zone. A timestamp without zone is taken as a wall clock time in
     * that zone.
     *
     * @param zone the zone
     * @return the reader
     */
    @Contract(value = "_ -> new", pure = true)
    public static @NotNull ValueReader<OffsetDateTime, Timestamp> offsetDateTime(ZoneId zone) {
        return ValueReader.create(
                t -> OffsetDateTime.ofInstant(t.toInstant(), zone),
                (row, name) -> row.getTimestamp(name, Calendars.of(zone)),
                (row, integer) -> row.getTimestamp(integer, Calendars.of(zone)));
    }

    /**
     * Reads a timestamp as a zoned date time in a zone. A timestamp without zone is taken as a wall clock time in
     * that zone.
     *
     * @param zone the zone
     * @return the reader
     */
    @Contract(value = "_ -> new", pure = true)
    public static @NotNull ValueReader<ZonedDateTime, Timestamp> zonedDateTime(ZoneId zone) {
        return ValueReader.create(
                t -> t.toInstant().atZone(zone),
                (row, name) -> row.getTimestamp(name, Calendars.of(zone)),
                (row, integer) -> row.getTimestamp(integer, Calendars.of(zone)));
    }

    @Contract(value = "_ -> new", pure = true)
    public static @NotNull ValueReader<LocalDateTime, Timestamp> localDateTime(Calendar calendar) {
        return ValueReader.create(
                Timestamp::toLocalDateTime,
                (row, name) -> row.getTimestamp(name, calendar),
                (row, integer) -> row.getTimestamp(integer, calendar));
    }

    @Contract(value = "_ -> new", pure = true)
    public static @NotNull ValueReader<OffsetDateTime, Timestamp> offsetDateTime(Calendar calendar) {
        ZoneId zone = Calendars.zone(calendar);
        return ValueReader.create(
                t -> OffsetDateTime.ofInstant(t.toInstant(), zone),
                (row, name) -> row.getTimestamp(name, calendar),
                (row, integer) -> row.getTimestamp(integer, calendar));
    }

    @Contract(value = "_ -> new", pure = true)
    public static @NotNull ValueReader<ZonedDateTime, Timestamp> zonedDateTime(Calendar calendar) {
        ZoneId zone = Calendars.zone(calendar);
        return ValueReader.create(
                t -> t.toInstant().atZone(zone),
                (row, name) -> row.getTimestamp(name, calendar),
                (row, integer) -> row.getTimestamp(integer, calendar));
    }

    @Contract(value = "_ -> new", pure = true)
    public static <T extends Enum<T>> @NotNull ValueReader<T, String> forEnum(Class<T> clazz) {
        return ValueReader.create(v -> Enum.valueOf(clazz, v), Row::getString, Row::getString);
    }

    /**
     * Reads a column as a {@link Long} that is {@code null} for SQL {@code NULL}, unlike {@link Row#getLong(String)}.
     */
    private static Long nullableLong(Row row, String column) throws SQLException {
        Object value = row.getObject(column);
        if (value == null) return null;
        return value instanceof Number number ? number.longValue() : row.getLong(column);
    }

    /**
     * Reads a column as a {@link Long} that is {@code null} for SQL {@code NULL}, unlike {@link Row#getLong(int)}.
     */
    private static Long nullableLong(Row row, int column) throws SQLException {
        Object value = row.getObject(column);
        if (value == null) return null;
        return value instanceof Number number ? number.longValue() : row.getLong(column);
    }
}
