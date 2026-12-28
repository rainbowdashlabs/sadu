/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.converter.standard;

import de.chojo.sadu.queries.converter.StandardValueConverter;

import java.util.UUID;

/**
 * Writes and reads a UUID as its text, for text columns.
 *
 * @see StandardValueConverter#UUID_STRING
 */
public final class UuidAsString extends DelegatingConverter<UUID, String> {
    /**
     * Creates the converter.
     */
    public UuidAsString() {
        super(StandardValueConverter.UUID_STRING);
    }
}
