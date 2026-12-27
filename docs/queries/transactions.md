---
title: Transactions
sidebar_position: 7
---

# Transactions

By default every execution is its own transaction. A single call or a whole batch is committed when it is done, and a
batch with a failed call is rolled back. This page shows how to run several queries in one transaction.

## Single transaction

`withSingleTransaction()` creates a configuration that keeps one connection for all its queries. Use it in a
try-with-resources block:

```java
try (var tx = config.withSingleTransaction()) {
    tx.query("UPDATE accounts SET balance = balance - ? WHERE id = ?")
            .single(Call.of().bind(100).bind(1))
            .update();
    tx.query("UPDATE accounts SET balance = balance + ? WHERE id = ?")
            .single(Call.of().bind(100).bind(2))
            .update();
}
```

What happens:

1. The first query takes a connection from the pool and turns off auto commit.
2. Every following query of `tx` uses the same connection.
3. At the end of the block SADU commits and closes the connection, but only if no query failed. If one failed,
   SADU rolls back and nothing is committed.

This needs an atomic configuration, which is the default. With `setAtomic(false)` the connection keeps auto commit on,
so each statement is committed right away and a failed query does not undo the others.

With the default configuration, start with `QueryConfiguration.getDefault().withSingleTransaction()`.

## Transactions on the current thread

`Transaction.begin()` binds a transaction to the current thread. Every query on this thread whose configuration uses
the same data source joins it, so the code running the queries needs no configuration handed to it:

```java
try (Transaction transaction = Transaction.begin()) {
    accounts.withdraw(1, 100);   // plain Query.query(...) calls inside
    accounts.deposit(2, 100);
    transaction.commit();
}
```

What happens:

1. The first query takes a connection from the pool and turns off auto commit. A transaction without queries takes
   no connection.
2. Every following query on this thread runs on that connection. It does not commit or close it, and keeps the rest
   of its configuration, such as the exception handler.
3. `commit()` commits and closes the connection and returns `true`. If a query failed, it rolls back instead and
   returns `false`; with `setThrowExceptions(true)` it throws a `TransactionRolledBack` carrying the first failure.
4. Leaving the block without `commit()`, also through an exception, rolls back.

`Transaction.begin()` uses the default configuration, `Transaction.begin(config)` the data source of another one.
`Transaction.run(...)` does the same for a block of work and returns whether it was committed; `Transaction.call(...)`
returns the result of the work, or empty if the transaction rolled back:

```java
boolean committed = Transaction.run(() -> accounts.transfer(1, 2, 100));
Optional<Account> account = Transaction.call(() -> accounts.create("lilly"));
```

Only queries on the thread that began the transaction join it, and the transaction must be ended on that thread too.
Work handed to another thread, an executor or a `CompletableFuture` runs outside of it. A configuration with its own
connection, from `withSingleTransaction()` or `withConnection(...)`, does not join either.

Always end a transaction. One that is left open stays bound to its thread with its connection, and every later
transaction on that thread joins it. In a thread pool that means unrelated work ends up in it.

### Nesting

Beginning a transaction while one is bound for the same data source joins the bound one. Its `commit()` leaves the
commit to the outermost transaction; its `rollback()`, or leaving it without `commit()`, rolls back the whole
transaction. Code that begins its own transaction therefore also works inside a larger one.

### Work after the commit

Some work must only run once the changes are visible to everyone, such as notifying other systems:

```java
Transaction.whenCommitted(() -> cache.invalidate(accountId));
```

It runs after the bound transaction committed, outside of it, and is dropped if the transaction rolls back. Without a
bound transaction it runs at once. `Transaction.whenCommitted(dataSource, ...)` does the same for another data source,
and `transaction.afterCommit(...)` registers work on a transaction you hold. Every piece of work runs even if an
earlier one throws; the first exception is thrown from `commit()` afterwards, with the data already committed. Work
registered on a transaction that is already committed runs at once.

### One transaction per request

Since the transaction belongs to the thread, a web framework can begin it before a request and end it afterwards,
which makes every request atomic. With Javalin:

```java
config.routes.before(ctx -> ctx.attribute("transaction", Transaction.begin()));
config.routes.after(ctx -> {
    Transaction transaction = ctx.attribute("transaction");
    if (transaction == null) return;
    if (ctx.status().getCode() < 400) {
        transaction.commit();
    } else {
        transaction.rollback();
    }
});
```

This needs the request to run on one thread from `before` to `after`, with no other request on that thread in between.
Asynchronous handlers, such as those using `ctx.future(...)`, break that; leave them out of the request transaction.
So do requests that run for a long time, such as imports streaming their progress, which would hold the connection
and its locks for as long.

## Chain queries

A read can store its result and start the next query. The next call can then use the stored value. In a single
transaction both run in the same transaction:

```java
try (var tx = config.withSingleTransaction()) {
    tx.query("INSERT INTO users(uuid, name) VALUES (?, ?) RETURNING id, uuid, name")
            .single(Call.of().bind(UUID.randomUUID(), UUIDAdapter.AS_STRING).bind("lilly"))
            .map(User.map())
            .storeOneAndAppend("user")
            .query("INSERT INTO birthdays(user_id, birthday) VALUES (:id, :date)")
            .single(storage -> Call.of()
                    .bind("id", storage.getAs("user", User.class).orElseThrow().id())
                    .bind("date", LocalDate.of(1990, 1, 1))
                    .asSingleCall())
            .insert();
}
```

`storeOneAndAppend(key)` stores the first row, `storeAllAndAppend(key)` stores all rows as a list. How to read
the storage is explained in [Calls](./calls.md#calls-from-stored-results). The example uses `RETURNING`, which
PostgreSQL supports.

Outside a single transaction you can chain queries too, but then each query is committed on its own.

`query(...)` after `storeOneAndAppend` or `storeAllAndAppend` takes [format arguments](./parameters.md#formatting-the-query) like
`Query.query(...)`. The SQL is only formatted when you pass some, so a `%` like in `LIKE 'a%'` needs no escaping
otherwise.

## Use your own connection

If you already have a connection, for example from another library, hand it to SADU with `withConnection`:

```java
Connection connection = dataSource.getConnection();

try (ConnectedQueryConfiguration tx = config.withConnection(connection)) {
    tx.query("INSERT INTO users(name) VALUES (?)")
            .single(Call.of().bind("lilly"))
            .insert();
}
```

SADU turns off auto commit on the connection before the first query, so all queries run in one transaction. At the
end of the block SADU commits, or rolls back if a query failed, and closes the connection. With `setAtomic(false)`
SADU turns auto commit on instead and only closes the connection. `close()` of
`ConnectedQueryConfiguration` is declared to throw `Exception`, so the surrounding code has to handle it.

Calling `withConnection` on a configuration that already has a connection commits and closes the old one first.
