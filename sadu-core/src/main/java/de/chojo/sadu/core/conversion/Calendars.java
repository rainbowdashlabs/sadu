/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.core.conversion;

import java.sql.Time;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Calendars and conversions for reading and writing time values in a fixed zone instead of the zone of the JVM.
 * <p>
 * A {@link Calendar} is not thread safe, so every call returns a new one. Calendars are Gregorian whatever the default
 * locale is.
 */
public final class Calendars {
    private Calendars() {
        throw new UnsupportedOperationException("This is a utility class.");
    }

    /**
     * A new calendar in UTC.
     *
     * @return the calendar
     */
    public static Calendar utc() {
        return of(ZoneOffset.UTC);
    }

    /**
     * A new calendar in a zone.
     *
     * @param zone the zone
     * @return the calendar
     */
    public static Calendar of(ZoneId zone) {
        return new GregorianCalendar(TimeZone.getTimeZone(zone), Locale.ROOT);
    }

    /**
     * The zone of a calendar.
     *
     * @param calendar the calendar
     * @return its zone
     */
    public static ZoneId zone(Calendar calendar) {
        return calendar.getTimeZone().toZoneId();
    }

    /**
     * The time of an offset time on the first day of the epoch, as a {@link Time} holding that instant. Written with a
     * calendar, it is stored as the time of day in the calendar's zone, with the offset that zone had on 1970-01-01.
     *
     * @param time the time
     * @return the time on the first day of the epoch
     */
    public static Time toTime(OffsetTime time) {
        return new Time(time.atDate(LocalDate.EPOCH).toInstant().toEpochMilli());
    }

    /**
     * The offset time of a {@link Time} read with a calendar, in the zone of that calendar on the first day of the
     * epoch.
     *
     * @param time the time
     * @param zone the zone of the calendar it was read with
     * @return the offset time
     */
    public static OffsetTime toOffsetTime(Time time, ZoneId zone) {
        return Instant.ofEpochMilli(time.getTime())
                .atZone(zone)
                .toOffsetDateTime()
                .toOffsetTime();
    }
}
