/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A record mapped from a row of the account table.
 */
public record Account(
        int id,
        String userName,
        Instant createdAt,
        LocalDateTime localCreatedAt,
        LocalDate day,
        Status status,
        Long score) {
    /**
     * The status of an account.
     */
    public enum Status {
        ACTIVE,
        BLOCKED
    }
}
