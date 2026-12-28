/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.converter.standard;

import de.chojo.sadu.queries.converter.StandardValueConverter;

import java.util.UUID;

/**
 * Writes and reads a UUID as 16 bytes, for binary columns such as MariaDB's and MySQL's {@code BINARY(16)}.
 *
 * @see StandardValueConverter#UUID_BYTES
 */
public final class UuidAsBytes extends DelegatingConverter<UUID, byte[]> {
    /**
     * Creates the converter.
     */
    public UuidAsBytes() {
        super(StandardValueConverter.UUID_BYTES);
    }
}
