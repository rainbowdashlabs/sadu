/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.converter.standard;

import de.chojo.sadu.queries.converter.StandardValueConverter;

import java.time.Instant;

/**
 * Writes and reads an instant as milliseconds since the epoch.
 *
 * @see StandardValueConverter#INSTANT_MILLIS
 */
public final class InstantAsMillis extends DelegatingConverter<Instant, Long> {
    /**
     * Creates the converter.
     */
    public InstantAsMillis() {
        super(StandardValueConverter.INSTANT_MILLIS);
    }
}
