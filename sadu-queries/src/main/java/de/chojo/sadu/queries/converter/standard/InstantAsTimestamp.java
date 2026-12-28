/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.converter.standard;

import de.chojo.sadu.queries.converter.StandardValueConverter;

import java.sql.Timestamp;
import java.time.Instant;

/**
 * Writes and reads an instant as a timestamp in UTC.
 *
 * @see StandardValueConverter#INSTANT_TIMESTAMP
 */
public final class InstantAsTimestamp extends DelegatingConverter<Instant, Timestamp> {
    /**
     * Creates the converter.
     */
    public InstantAsTimestamp() {
        super(StandardValueConverter.INSTANT_TIMESTAMP);
    }
}
