/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.queries;

import de.chojo.sadu.PostgresDatabase;
import de.chojo.sadu.queries.api.call.Call;
import de.chojo.sadu.queries.api.configuration.QueryConfiguration;
import de.chojo.sadu.queries.api.transaction.Transaction;
import de.chojo.sadu.queries.api.transaction.TransactionRolledBack;
import de.chojo.sadu.queries.configuration.QueryConfigurationBuilder;
import de.chojo.sadu.queries.exception.WrappedQueryExecutionException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import static de.chojo.sadu.PostgresDatabase.createContainer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThreadTransactionTest {
    private static PostgresDatabase.Database db;
    private final List<SQLException> handled = new ArrayList<>();
    private QueryConfiguration previous;
    private QueryConfiguration config;

    @BeforeAll
    static void beforeAll() throws IOException, SQLException {
        db = createContainer("postgres", "postgres");
    }

    @AfterAll
    static void afterAll() {
        db.close();
    }

    @BeforeEach
    void setUp() {
        config = new QueryConfigurationBuilder(db.dataSource())
                .setExceptionHandler(handled::add)
                .build();
        previous = QueryConfiguration.DEFAULT.get();
        QueryConfiguration.setDefault(config);
        config.query("DELETE FROM users").single().delete();
    }

    @AfterEach
    void tearDown() {
        Transaction.current(db.dataSource()).ifPresent(Transaction::close);
        QueryConfiguration.DEFAULT.set(previous);
    }

    @Test
    void queriesOnTheThreadJoinAndCommitTogether() {
        try (Transaction transaction = Transaction.begin(config)) {
            insertUser(config, "first");
            insertUser(config, "second");

            assertEquals(2, countUsers());
            assertEquals(0, countUsersElsewhere());
            assertTrue(transaction.commit());
        }

        assertEquals(2, countUsers());
        assertTrue(Transaction.current(db.dataSource()).isEmpty());
        assertTrue(handled.isEmpty());
    }

    @Test
    void closingWithoutCommitRollsBack() {
        try (Transaction ignored = Transaction.begin(config)) {
            insertUser(config, "first");
        }

        assertEquals(0, countUsers());
        assertTrue(Transaction.current(db.dataSource()).isEmpty());
    }

    @Test
    void aFailedStatementRollsTheWholeTransactionBack() {
        try (Transaction transaction = Transaction.begin(config)) {
            insertUser(config, "first");
            config.query("INSERT INTO missing_table(id) VALUES (1)").single().insert();

            assertTrue(transaction.rollbackOnly());
            assertFalse(transaction.commit());
            assertEquals(1, transaction.exceptions().size());
        }

        assertEquals(0, countUsers());
        assertEquals(1, handled.size());
    }

    @Test
    void aThrowingConfigurationThrowsWhenTheCommitRollsBack() {
        QueryConfiguration throwing = config.edit().setThrowExceptions(true).build();

        try (Transaction transaction = Transaction.begin(throwing)) {
            insertUser(throwing, "first");
            assertThrows(
                    WrappedQueryExecutionException.class,
                    () -> throwing.query("INSERT INTO missing_table(id) VALUES (1)")
                            .single()
                            .insert());

            assertEquals(1, transaction.exceptions().size());
            assertThrows(TransactionRolledBack.class, transaction::commit);
        }

        assertEquals(0, countUsers());
    }

    @Test
    void aNestedTransactionJoinsTheOuterOne() {
        try (Transaction outer = Transaction.begin(config)) {
            try (Transaction inner = Transaction.begin(config)) {
                insertUser(config, "inner");
                assertTrue(inner.commit());
            }
            assertEquals(0, countUsersElsewhere());
            assertSame(outer, Transaction.current(db.dataSource()).orElseThrow());
            assertTrue(outer.commit());
        }

        assertEquals(1, countUsers());
    }

    @Test
    void aRollbackOfANestedTransactionRollsBackTheOuterOne() {
        try (Transaction outer = Transaction.begin(config)) {
            insertUser(config, "outer");
            try (Transaction ignored = Transaction.begin(config)) {
                insertUser(config, "inner");
            }

            assertTrue(outer.rollbackOnly());
            assertFalse(outer.commit());
        }

        assertEquals(0, countUsers());
    }

    @Test
    void aConfigurationWithItsOwnConnectionDoesNotJoin() {
        try (Transaction ignored = Transaction.begin(config)) {
            try (var single = config.withSingleTransaction()) {
                insertUser(single, "own");
            }
            insertUser(config, "joined");
        }

        assertEquals(1, countUsers());
    }

    @Test
    void anotherThreadDoesNotJoin() {
        try (Transaction ignored = Transaction.begin(config)) {
            CompletableFuture.runAsync(() -> insertUser(config, "elsewhere")).join();
        }

        assertEquals(1, countUsers());
    }

    @Test
    void aTransactionWithoutQueriesTakesNoConnection() {
        AtomicInteger taken = new AtomicInteger();
        DataSource counting = (DataSource) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {DataSource.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getConnection")) taken.incrementAndGet();
                    return method.invoke(db.dataSource(), args);
                });
        QueryConfiguration countingConfig = new QueryConfigurationBuilder(counting).build();

        try (Transaction transaction = Transaction.begin(countingConfig)) {
            assertTrue(transaction.commit());
        }
        assertEquals(0, taken.get());

        try (Transaction transaction = Transaction.begin(countingConfig)) {
            insertUser(countingConfig, "first");
            insertUser(countingConfig, "second");
            assertTrue(transaction.commit());
        }
        assertEquals(1, taken.get());
    }

    @Test
    void workAfterTheCommitRunsOnlyOnceCommitted() {
        List<String> ran = new ArrayList<>();
        try (Transaction transaction = Transaction.begin(config)) {
            Transaction.whenCommitted(() -> ran.add("dropped"));
        }

        try (Transaction transaction = Transaction.begin(config)) {
            insertUser(config, "first");
            Transaction.whenCommitted(() -> ran.add("committed " + countUsersElsewhere()));
            try (Transaction inner = Transaction.begin(config)) {
                inner.afterCommit(() -> ran.add("joined"));
                inner.commit();
            }
            assertTrue(ran.isEmpty());
            assertTrue(transaction.commit());
        }
        Transaction.whenCommitted(() -> ran.add("without"));

        assertEquals(List.of("committed 1", "joined", "without"), ran);
    }

    @Test
    void runCommitsTheWorkOrRollsItBack() {
        assertTrue(Transaction.run(() -> insertUser(config, "first")));
        assertEquals(Optional.of(2L), Transaction.call(() -> {
            insertUser(config, "second");
            return countUsers();
        }));
        assertFalse(Transaction.run(() -> {
            insertUser(config, "third");
            config.query("INSERT INTO missing_table(id) VALUES (1)").single().insert();
        }));
        assertThrows(
                IllegalStateException.class,
                () -> Transaction.run(() -> {
                    insertUser(config, "fourth");
                    throw new IllegalStateException("failed");
                }));

        assertEquals(2, countUsers());
        assertTrue(Transaction.current().isEmpty());
    }

    @Test
    void aRollbackOfANestedTransactionThrowsOnCommitOfAThrowingConfiguration() {
        QueryConfiguration throwing = config.edit().setThrowExceptions(true).build();

        try (Transaction outer = Transaction.begin(throwing)) {
            insertUser(throwing, "outer");
            try (Transaction ignored = Transaction.begin(throwing)) {
                insertUser(throwing, "inner");
            }

            TransactionRolledBack rolledBack = assertThrows(TransactionRolledBack.class, outer::commit);
            assertTrue(rolledBack.getCause() instanceof IllegalStateException);
        }

        assertEquals(0, countUsers());
    }

    @Test
    void aRuntimeFailureInsideAQueryRollsBack() {
        try (Transaction transaction = Transaction.begin(config)) {
            assertThrows(
                    NullPointerException.class,
                    () -> config.query(
                                    "INSERT INTO users(uuid, name) VALUES (gen_random_uuid(), 'mapped') RETURNING name")
                            .single()
                            .map(row -> {
                                throw new NullPointerException("mapper");
                            })
                            .first());

            assertTrue(transaction.rollbackOnly());
            assertFalse(transaction.commit());
        }

        assertEquals(0, countUsers());
    }

    @Test
    void aFailingCommitRollsBackAndDropsTheWorkAfterIt() {
        config.query("CREATE TABLE IF NOT EXISTS deferred(id INT UNIQUE DEFERRABLE INITIALLY DEFERRED)")
                .single()
                .insert();
        config.query("DELETE FROM deferred").single().delete();
        List<String> ran = new ArrayList<>();

        try (Transaction transaction = Transaction.begin(config)) {
            insertUser(config, "first");
            config.query("INSERT INTO deferred(id) VALUES (1), (1)").single().insert();
            transaction.afterCommit(() -> ran.add("committed"));

            assertFalse(transaction.commit());
            assertEquals(1, transaction.exceptions().size());
        }

        assertEquals(0, countUsers());
        assertTrue(ran.isEmpty());
        assertEquals(1, handled.size());
    }

    @Test
    void workAfterTheCommitIsDroppedWhenTheWorkThrows() {
        List<String> ran = new ArrayList<>();

        assertThrows(
                IllegalStateException.class,
                () -> Transaction.run(() -> {
                    Transaction.whenCommitted(() -> ran.add("dropped"));
                    throw new IllegalStateException("failed");
                }));

        assertTrue(ran.isEmpty());
    }

    @Test
    void everyPieceOfWorkAfterTheCommitRunsEvenIfOneThrows() {
        List<String> ran = new ArrayList<>();

        try (Transaction transaction = Transaction.begin(config)) {
            insertUser(config, "first");
            transaction.afterCommit(() -> {
                throw new IllegalStateException("first");
            });
            transaction.afterCommit(() -> ran.add("second"));

            assertThrows(IllegalStateException.class, transaction::commit);
            transaction.afterCommit(() -> ran.add("late"));
        }

        assertEquals(List.of("second", "late"), ran);
        assertEquals(1, countUsers());
    }

    @Test
    void eachDataSourceHasItsOwnTransaction() {
        DataSource other = (DataSource) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] {DataSource.class},
                (proxy, method, args) -> method.invoke(db.dataSource(), args));
        QueryConfiguration otherConfig = new QueryConfigurationBuilder(other).build();
        List<String> ran = new ArrayList<>();

        try (Transaction first = Transaction.begin(config)) {
            try (Transaction second = Transaction.begin(otherConfig)) {
                insertUser(otherConfig, "other");
                Transaction.whenCommitted(other, () -> ran.add("other"));
                assertTrue(second.commit());
            }
            assertEquals(List.of("other"), ran);
            assertTrue(Transaction.current(other).isEmpty());
            assertSame(first, Transaction.current(db.dataSource()).orElseThrow());
            insertUser(config, "first");
        }

        assertEquals(1, countUsers());
        assertTrue(Transaction.current(db.dataSource()).isEmpty());
    }

    @Test
    void aTransactionEndsOnlyOnTheThreadThatBeganIt() {
        Transaction transaction = Transaction.begin(config);
        insertUser(config, "first");

        CompletableFuture<Throwable> ended = CompletableFuture.supplyAsync(() -> {
            try {
                transaction.commit();
                return null;
            } catch (IllegalStateException e) {
                return e;
            }
        });

        assertTrue(ended.join() instanceof IllegalStateException);
        assertTrue(transaction.commit());
        assertEquals(1, countUsers());
    }

    private static void insertUser(QueryConfiguration conf, String name) {
        conf.query("INSERT INTO users(uuid, name) VALUES (gen_random_uuid(), ?)")
                .single(Call.of().bind(name))
                .insert();
    }

    private long countUsers() {
        return config.query("SELECT count(*) AS count FROM users")
                .single()
                .map(row -> row.getLong("count"))
                .first()
                .orElseThrow();
    }

    private long countUsersElsewhere() {
        return CompletableFuture.supplyAsync(this::countUsers).join();
    }
}
