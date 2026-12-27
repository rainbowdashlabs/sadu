/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.api.transaction;

import de.chojo.sadu.queries.api.configuration.QueryConfiguration;
import de.chojo.sadu.queries.api.exception.ExceptionHolder;
import de.chojo.sadu.queries.transaction.TransactionImpl;

import java.util.Optional;
import java.util.function.Supplier;

import javax.sql.DataSource;

/**
 * A transaction bound to the current thread. Every query on this thread whose configuration uses the same data source
 * joins it, until it is committed or rolled back, so code taking part in it needs no configuration handed to it.
 *
 * <pre>{@code
 * try (Transaction transaction = Transaction.begin()) {
 *     query("INSERT INTO ...").single(call().bind(name)).insert();
 *     transaction.commit();
 * }
 * }</pre>
 *
 * <p>
 * The connection is taken from the data source on the first query, so a transaction that runs none takes none.
 * Queries keep their configuration, apart from the connection: they neither commit nor close it. A configuration with
 * its own connection, such as one from {@link QueryConfiguration#withSingleTransaction()}, does not join.
 *
 * <p>
 * The binding belongs to the thread that began the transaction, and it must be ended on that thread; ending it on
 * another one throws an {@link IllegalStateException}. Work handed to another thread, an executor or a
 * {@link java.util.concurrent.CompletableFuture} does not join it. Always end a transaction: one left open stays bound
 * to its thread with its connection, and every later transaction of that thread joins it. Do not begin one around
 * asynchronous work whose thread runs other work before it ends, such as an asynchronous request handler.
 *
 * <p>
 * A statement that fails inside the transaction marks it for rollback; {@link #commit()} then rolls back. Beginning a
 * transaction while one is bound for the same data source joins the bound one: only the outermost one ends it, and a
 * rollback of a joined one rolls back the whole transaction.
 */
public interface Transaction extends AutoCloseable, ExceptionHolder {
    /**
     * Begins a transaction for the data source of the default configuration, or joins the one bound to this thread.
     *
     * @return the transaction
     */
    static Transaction begin() {
        return begin(QueryConfiguration.getDefault());
    }

    /**
     * Begins a transaction for the data source of the configuration, or joins the one bound to this thread. The
     * configuration decides how failures of committing and rolling back are handled.
     *
     * @param configuration the configuration
     * @return the transaction
     */
    static Transaction begin(QueryConfiguration configuration) {
        return TransactionImpl.begin(configuration);
    }

    /**
     * Runs the work in a transaction of the default configuration and commits it.
     *
     * @param work the work
     * @return true if the transaction was committed, false if it was rolled back because a statement failed
     * @throws RuntimeException the exception the work threw, after rolling back
     */
    static boolean run(Runnable work) {
        return run(QueryConfiguration.getDefault(), work);
    }

    /**
     * Runs the work in a transaction for the data source of the configuration and commits it.
     *
     * @param configuration the configuration
     * @param work          the work
     * @return true if the transaction was committed, false if it was rolled back because a statement failed
     * @throws RuntimeException the exception the work threw, after rolling back
     */
    static boolean run(QueryConfiguration configuration, Runnable work) {
        try (Transaction transaction = begin(configuration)) {
            work.run();
            return transaction.commit();
        }
    }

    /**
     * Runs work with a result in a transaction of the default configuration and commits it.
     *
     * @param work the work
     * @param <T>  the result of the work
     * @return the result of the work, or empty if the transaction was rolled back because a statement failed or the
     *         work returned null
     * @throws RuntimeException the exception the work threw, after rolling back
     */
    static <T> Optional<T> call(Supplier<T> work) {
        return call(QueryConfiguration.getDefault(), work);
    }

    /**
     * Runs work with a result in a transaction for the data source of the configuration and commits it.
     *
     * @param configuration the configuration
     * @param work          the work
     * @param <T>           the result of the work
     * @return the result of the work, or empty if the transaction was rolled back because a statement failed or the
     *         work returned null
     * @throws RuntimeException the exception the work threw, after rolling back
     */
    static <T> Optional<T> call(QueryConfiguration configuration, Supplier<T> work) {
        try (Transaction transaction = begin(configuration)) {
            T result = work.get();
            return transaction.commit() ? Optional.ofNullable(result) : Optional.empty();
        }
    }

    /**
     * The transaction bound to this thread for the data source of the default configuration.
     *
     * @return the transaction, or empty if none is bound
     */
    static Optional<Transaction> current() {
        return current(QueryConfiguration.getDefault().dataSource());
    }

    /**
     * The transaction bound to this thread for a data source.
     *
     * @param dataSource the data source
     * @return the transaction, or empty if none is bound
     */
    static Optional<Transaction> current(DataSource dataSource) {
        return TransactionImpl.bound(dataSource).map(Transaction.class::cast);
    }

    /**
     * Runs the work once the transaction bound to this thread for the default configuration is committed, or at once
     * if none is bound. The work is dropped if the transaction rolls back.
     *
     * @param work the work
     */
    static void whenCommitted(Runnable work) {
        whenCommitted(QueryConfiguration.getDefault().dataSource(), work);
    }

    /**
     * Runs the work once the transaction bound to this thread for a data source is committed, or at once if none is
     * bound. The work is dropped if the transaction rolls back.
     *
     * @param dataSource the data source
     * @param work       the work
     */
    static void whenCommitted(DataSource dataSource, Runnable work) {
        current(dataSource).ifPresentOrElse(transaction -> transaction.afterCommit(work), work);
    }

    /**
     * Commits the transaction, or rolls it back if a statement failed. A joined transaction leaves this to the
     * outermost one.
     *
     * @return true if the transaction was committed, or for a joined one, if nothing failed so far
     * @throws TransactionRolledBack if the transaction rolled back and its configuration throws exceptions
     * @throws IllegalStateException if called on another thread than the one that began the transaction
     */
    boolean commit();

    /**
     * Rolls the transaction back. A joined transaction marks the whole transaction for rollback.
     *
     * @throws IllegalStateException if called on another thread than the one that began the transaction
     */
    void rollback();

    /**
     * Registers work to run once the transaction is committed, outside of it. The work is dropped if it rolls back,
     * and runs at once if the transaction is already committed, throwing its exception from here. Work registered
     * before the commit runs even if an earlier one throws; the first exception is thrown from {@link #commit()}
     * afterwards, with the data already committed.
     *
     * @param work the work
     */
    void afterCommit(Runnable work);

    /**
     * Whether a statement failed or a rollback was requested, so the transaction can only roll back.
     *
     * @return true if the transaction will roll back
     */
    boolean rollbackOnly();

    /**
     * Rolls the transaction back unless it was committed or rolled back already.
     *
     * @throws IllegalStateException if the transaction is still open and this is another thread than the one that
     *                               began it
     */
    @Override
    void close();
}
