/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.converter.standard;

import de.chojo.sadu.queries.converter.StandardValueConverter;

import java.sql.Timestamp;
import java.time.OffsetDateTime;

/**
 * Writes an offset date time as a timestamp in UTC and reads it with offset UTC.
 *
 * @see StandardValueConverter#OFFSET_DATE_TIME
 */
public final class OffsetDateTimeAsTimestamp extends DelegatingConverter<OffsetDateTime, Timestamp> {
    /**
     * Creates the converter.
     */
    public OffsetDateTimeAsTimestamp() {
        super(StandardValueConverter.OFFSET_DATE_TIME);
    }
}
