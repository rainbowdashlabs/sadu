/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.converter.standard;

import de.chojo.sadu.queries.converter.StandardValueConverter;

import java.sql.Time;
import java.time.OffsetTime;

/**
 * Writes an offset time as a time in UTC and reads it with offset UTC.
 *
 * @see StandardValueConverter#OFFSET_TIME
 */
public final class OffsetTimeAsTime extends DelegatingConverter<OffsetTime, Time> {
    /**
     * Creates the converter.
     */
    public OffsetTimeAsTime() {
        super(StandardValueConverter.OFFSET_TIME);
    }
}
