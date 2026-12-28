---
title: Parameters
sidebar_position: 3
---

# Parameters

Parameters keep user input out of your SQL. You mark them in the query and bind the values on a `Call`.

## Indexed parameters

Write `?` for each parameter and bind the values in the same order:

```java
Query.query("SELECT * FROM users WHERE id = ? AND name = ?")
        .single(Call.of().bind(1).bind("lilly"))
        .map(User.map())
        .first();
```

## Named parameters

Write `:name` instead of `?` and bind the value with its name. The name is given without the colon:

```java
Query.query("SELECT * FROM users WHERE id = :id AND name = :name")
        .single(Call.of().bind("id", 1).bind("name", "lilly"))
        .map(User.map())
        .first();
```

A named parameter can appear more than once. Every place gets the same value:

```sql
SELECT * FROM users WHERE name = :name OR nickname = :name
```

Rules for names:

- A name contains only letters and underscores: `:user_name` works, `:name2` does not.
- The colon must come right after whitespace (a space, a tab or a line break), a comma, `=` or `(`.

So `id = :id`, `(:a, :b)` and `name=:name` work. A cast like `:id::uuid` also works.

## Mixing both

You can mix indexed and named parameters in one query. Indexed values are counted on their own, so only their order
matters:

```java
Query.query("SELECT * FROM users WHERE id = :id AND name = ?")
        .single(Call.of().bind("lilly").bind("id", 1));
```

## Checks

Before a statement runs, SADU checks the call against the query and throws an `IllegalQueryParameterException` if:

- fewer or more indexed values are bound than there are `?` in the query,
- a named parameter is bound that is not in the query,
- a named parameter in the query has no value.

SADU finds `?` and `:name` everywhere in the SQL, also inside string literals and comments.

## Types

`bind` has an overload for the usual Java types, each with and without a name:

| Java type | Written with |
|---|---|
| `String` | `setString` |
| `Short`, `Integer`, `Long`, `Float`, `Double`, `BigDecimal`, `Boolean`, `Byte` | the matching setter |
| `byte[]` | `setBytes` |
| `Enum` | `setString` with the name of the constant |
| `java.sql.Date`, `Time`, `Timestamp` | the matching setter |
| `LocalDate`, `LocalTime`, `LocalDateTime` | converted to `Date`, `Time`, `Timestamp` |
| `ZonedDateTime`, `OffsetDateTime` | converted to a `Timestamp` of the same instant, in UTC for a column without zone |
| `OffsetTime` | converted to a `Time` with the time of day in UTC |
| `Ref`, `Blob`, `Clob`, `URL`, `RowId` | the matching setter |

`null` is fine for every type. SADU then calls `setNull` with a matching SQL type.

## Arrays and lists

To bind an SQL array, pass the values and the column type of your database:

```java
Query.query("INSERT INTO scores(user_id, points) VALUES (?, ?)")
        .single(Call.of().bind(1).bind(List.of(10, 20, 30), PostgreSqlTypes.INTEGER))
        .insert();
```

This works with a `Collection` or an `Object[]`. The column types are listed on [Databases](../databases.mdx#column-types).
Your database and its driver must support arrays. PostgreSQL does.

## Adapters

For types without an overload, or when you want a different format, pass an adapter as the last argument. A good
example is `UUID`, which you can store as text or as bytes:

```java
Call.of().bind(uuid, UUIDAdapter.AS_STRING);
Call.of().bind("id", uuid, UUIDAdapter.AS_BYTES);
```

`StandardAdapter` has adapters for more cases:

| Adapter | Writes |
|---|---|
| `INSTANT_AS_TIMESTAMP` | an `Instant` as `Timestamp` |
| `INSTANT_AS_MILLIS`, `INSTANT_AS_SECONDS` | an `Instant` as epoch milliseconds or seconds (`long`) |
| `instant(ZoneId)`, `offsetDateTime(ZoneId)`, `zonedDateTime(ZoneId)`, `offsetTime(ZoneId)` | the time types with the wall clock time of another zone, for a column without zone; for `offsetTime` use a fixed `ZoneOffset` |
| `localDate(Calendar)`, `localTime(Calendar)`, `localDateTime(Calendar)`, `offsetTime(Calendar)`, `offsetDateTime(Calendar)`, `zonedDateTime(Calendar)` | the time types with a calendar |

The [value converters](./results.md#value-converters) work as adapters too. They write and read the same format, so
both sides stay in sync. How time values are written is described in [Time zones](./results.md#time-zones).

### Your own adapter

`Adapter.create` builds an adapter from a setter and the SQL type to use for `null`:

```java
Adapter<Color> colorAdapter = Adapter.create(
        (stmt, index, color) -> stmt.setInt(index, color.getRGB()),
        Types.INTEGER);

Call.of().bind(Color.RED, colorAdapter);
```

If an existing setter fits, pass a mapping function instead:

```java
Adapter<Color> colorAdapter = Adapter.create(PreparedStatement::setInt, Types.INTEGER, Color::getRGB);
```

## Parameters from an object

A `ParameterSource` supplies the values of named parameters, so you do not bind them one by one:

```java
Query.query("INSERT INTO users(id, user_name) VALUES (:id, :user_name)")
        .single(Call.of().bind(source))
        .insert();
```

SADU asks the source only for the names in the query that no explicit `bind` of the same call covers, without the
colon. An explicit `bind` wins, wherever it is in the call. Names the query does not use are never asked for, and a
name that neither a `bind` nor a source supplies fails the query as described in [Checks](#checks). With several
sources, the first one that supplies a name wins.

A source returns a `ParameterValue`, or an empty `Optional` for a name it does not know:

```java
ParameterSource source = name -> switch (name) {
    case "id" -> Optional.of(ParameterValue.of(1, StandardAdapter.INTEGER));
    case "user_name" -> Optional.of(ParameterValue.of("lilly", StandardAdapter.STRING));
    default -> Optional.empty();
};
```

`ParameterValue.of(value, adapter)` writes with an adapter and sets `null` as the SQL type of the adapter.
`ParameterValue.ofObject(value)` leaves the value to the driver's `setObject`.

`sadu-jackson` supplies the properties of any object this way, see
[Mapping with Jackson](../mapping/jackson.md#parameters-from-an-object).

## Formatting the query

`Query.query` takes extra arguments that are put into the SQL with `String.formatted(...)` before the parameters are
parsed. Use it for table or column names that you can not pass as a parameter:

```java
Query.query("SELECT * FROM %s WHERE id = ?", tableName)
        .single(Call.of().bind(1));
```

:::danger
Never put user input into the SQL this way. Formatted values are not escaped.
:::

When you pass format arguments, write a literal `%` in your SQL as `%%`.

SADU parses each distinct SQL text once and keeps the result for the lifetime of the application. Formatting the
query with changing values creates a new entry every time. Use parameters for values.
