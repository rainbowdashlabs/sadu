/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.converter.standard;

import de.chojo.sadu.queries.converter.StandardValueConverter;

import java.sql.Timestamp;
import java.time.ZonedDateTime;

/**
 * Writes a zoned date time as a timestamp in UTC and reads it in UTC.
 *
 * @see StandardValueConverter#ZONED_DATE_TIME
 */
public final class ZonedDateTimeAsTimestamp extends DelegatingConverter<ZonedDateTime, Timestamp> {
    /**
     * Creates the converter.
     */
    public ZonedDateTimeAsTimestamp() {
        super(StandardValueConverter.ZONED_DATE_TIME);
    }
}
