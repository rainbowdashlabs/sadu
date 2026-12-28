/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.converter.standard;

import de.chojo.sadu.queries.converter.StandardValueConverter;

import java.time.Instant;

/**
 * Writes and reads an instant as seconds since the epoch.
 *
 * @see StandardValueConverter#INSTANT_SECONDS
 */
public final class InstantAsSeconds extends DelegatingConverter<Instant, Long> {
    /**
     * Creates the converter.
     */
    public InstantAsSeconds() {
        super(StandardValueConverter.INSTANT_SECONDS);
    }
}
