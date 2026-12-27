/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.api.transaction;

import org.jetbrains.annotations.Nullable;

/**
 * Thrown by {@link Transaction#commit()} when the transaction rolled back instead and its configuration throws
 * exceptions. The cause is the first failure inside the transaction.
 */
public class TransactionRolledBack extends RuntimeException {
    /**
     * Creates the exception.
     *
     * @param cause the first failure inside the transaction, or null if none was recorded
     */
    public TransactionRolledBack(@Nullable Throwable cause) {
        super(
                cause == null
                        ? "The transaction was rolled back"
                        : "The transaction was rolled back: " + cause.getMessage(),
                cause);
    }
}
