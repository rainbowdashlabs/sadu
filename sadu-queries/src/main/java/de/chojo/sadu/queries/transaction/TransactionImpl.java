/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries.transaction;

import de.chojo.sadu.queries.api.configuration.QueryConfiguration;
import de.chojo.sadu.queries.api.transaction.Transaction;
import de.chojo.sadu.queries.api.transaction.TransactionRolledBack;
import org.jetbrains.annotations.Nullable;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.sql.DataSource;

/**
 * The transactions bound to threads. The outermost transaction of a data source holds the connection, the failures
 * and the work to run after the commit; a joined one passes everything on to it. A transaction may only be ended on
 * the thread that began it. Data sources are distinguished by identity.
 */
public final class TransactionImpl implements Transaction {
    private static final ThreadLocal<Map<DataSource, TransactionImpl>> BOUND = new ThreadLocal<>();

    private final QueryConfiguration configuration;
    private final @Nullable TransactionImpl outer;
    private final Map<DataSource, TransactionImpl> binding;
    private final Thread owner = Thread.currentThread();
    private final List<Exception> exceptions = new ArrayList<>();
    private final List<Runnable> afterCommit = new ArrayList<>();
    private @Nullable Connection connection;
    private boolean rollbackOnly;
    private boolean finished;
    private boolean committed;

    private TransactionImpl(
            QueryConfiguration configuration,
            @Nullable TransactionImpl outer,
            Map<DataSource, TransactionImpl> binding) {
        this.configuration = configuration;
        this.outer = outer;
        this.binding = binding;
    }

    /**
     * Begins a transaction for the data source of the configuration, or joins the one bound to this thread.
     *
     * @param configuration the configuration
     * @return the transaction
     */
    public static TransactionImpl begin(QueryConfiguration configuration) {
        Map<DataSource, TransactionImpl> binding = BOUND.get();
        if (binding == null) {
            binding = new IdentityHashMap<>();
            BOUND.set(binding);
        }
        TransactionImpl bound = binding.get(configuration.dataSource());
        if (bound != null) return new TransactionImpl(configuration, bound, binding);
        TransactionImpl transaction = new TransactionImpl(configuration, null, binding);
        binding.put(configuration.dataSource(), transaction);
        return transaction;
    }

    /**
     * The outermost transaction bound to this thread for a data source.
     *
     * @param dataSource the data source
     * @return the transaction, or empty if none is bound
     */
    public static Optional<TransactionImpl> bound(DataSource dataSource) {
        Map<DataSource, TransactionImpl> binding = BOUND.get();
        return binding == null ? Optional.empty() : Optional.ofNullable(binding.get(dataSource));
    }

    /**
     * The connection of the transaction, taken from the data source on first use with auto commit off.
     *
     * @return the connection
     * @throws SQLException if no connection could be taken or prepared, or the transaction has ended
     */
    public Connection connection() throws SQLException {
        if (outer != null) return outer.connection();
        if (finished) throw new SQLException("The transaction has already ended");
        if (connection == null) {
            Connection taken = configuration.dataSource().getConnection();
            try {
                taken.setAutoCommit(false);
            } catch (SQLException e) {
                taken.close();
                throw e;
            }
            connection = taken;
        }
        return connection;
    }

    @Override
    public boolean commit() {
        checkThread();
        if (outer != null) {
            finished = true;
            return !outer.rollbackOnly();
        }
        if (finished) return committed;
        if (!rollbackOnly) committed = end(true);
        if (!committed) {
            if (!finished) end(false);
            if (configuration.throwExceptions()) throw new TransactionRolledBack(firstFailure());
            return false;
        }
        runAfterCommit();
        return true;
    }

    @Override
    public void rollback() {
        checkThread();
        if (outer != null) {
            if (!finished && !outer.finished) {
                outer.logException(new IllegalStateException("A joined transaction was rolled back"));
            }
            finished = true;
            return;
        }
        if (finished) return;
        rollbackOnly = true;
        end(false);
    }

    @Override
    public void afterCommit(Runnable work) {
        if (outer != null) {
            outer.afterCommit(work);
            return;
        }
        if (!finished) {
            afterCommit.add(work);
        } else if (committed) {
            work.run();
        }
    }

    @Override
    public boolean rollbackOnly() {
        return outer != null ? outer.rollbackOnly() : rollbackOnly;
    }

    @Override
    public void close() {
        if (!finished) rollback();
    }

    @Override
    public List<Exception> exceptions() {
        return outer != null ? outer.exceptions() : exceptions;
    }

    @Override
    public void logException(Exception e) {
        if (outer != null) {
            outer.logException(e);
            return;
        }
        exceptions.add(e);
        rollbackOnly = true;
    }

    private void checkThread() {
        if (Thread.currentThread() != owner) {
            throw new IllegalStateException("A transaction must be ended on the thread that began it");
        }
    }

    private @Nullable Exception firstFailure() {
        return exceptions.isEmpty() ? null : exceptions.getFirst();
    }

    private boolean end(boolean commit) {
        finished = true;
        binding.remove(configuration.dataSource());
        if (binding.isEmpty()) BOUND.remove();
        Connection conn = connection;
        connection = null;
        if (conn == null) return commit;
        boolean done = finish(conn, commit);
        release(conn);
        return done;
    }

    private boolean finish(Connection conn, boolean commit) {
        try {
            if (commit) {
                conn.commit();
            } else {
                conn.rollback();
            }
            return commit;
        } catch (SQLException e) {
            logException(e);
            configuration.exceptionHandler().accept(e);
            if (commit) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                }
            }
            return false;
        }
    }

    private void release(Connection conn) {
        try (conn) {
            conn.setAutoCommit(true);
        } catch (SQLException e) {
            configuration.exceptionHandler().accept(e);
        }
    }

    private void runAfterCommit() {
        RuntimeException failure = null;
        for (Runnable work : afterCommit) {
            try {
                work.run();
            } catch (RuntimeException e) {
                if (failure == null) {
                    failure = e;
                } else {
                    failure.addSuppressed(e);
                }
            }
        }
        afterCommit.clear();
        if (failure != null) throw failure;
    }
}
