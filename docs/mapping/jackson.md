---
title: Mapping with Jackson
sidebar_position: 4
---

# Mapping with Jackson

`sadu-jackson` maps rows onto records and beans with [Jackson 3](https://github.com/FasterXML/jackson), so you need no
mapper for them. It also binds the properties of an object as named parameters. Add
`de.chojo.sadu:sadu-jackson:2.5.0`; it brings `sadu-queries` and `tools.jackson.core:jackson-databind`.

## Set it up

Set a `JacksonMapping` as the fallback of your registry, with the `ObjectMapper` of your project:

```java
JacksonMapping jackson = JacksonMapping.create(JsonMapper.builder().build());

RowMapperRegistry registry = new RowMapperRegistry()
        .register(PostgresqlMapper.getDefaultMapper())
        .fallback(jackson);

QueryConfiguration config = QueryConfiguration.builder(dataSource)
        .setRowMapperRegistry(registry)
        .build();
```

Adding the dependency changes nothing until you set the fallback. Registered mappers and `@MappingProvider` keep
priority; the fallback is asked only for classes without them, see
[How SADU picks a mapper](./index.md#how-sadu-picks-a-mapper).

Then map onto any record or bean:

```java
public record User(int id, String userName, Instant createdAt) {}

List<User> users = Query.query("SELECT id, user_name, created_at FROM users")
        .single()
        .mapAs(User.class)
        .all();
```

## Columns and properties

Jackson builds the object as it would from JSON, with the same creators, property names, `@JsonProperty`, naming
strategy and defaults. A column fills the property with the same name. An exact match wins; otherwise case and
underscores are ignored, so `created_at` fills `createdAt`.

- Columns without a property are ignored.
- Properties without a column are left to Jackson: `null`, or the default of a primitive.
- If no column fits any property, SADU throws a `MappingException`.

The [mapper options](./index.md#mapper-options) work as well. An alias maps a property to another column:
`new MapperConfig().addAlias("user_name", "shown_name")` fills `userName` from `shown_name`. With `strict()`, every
property needs a column and every column a property.

A value that cannot be read or converted, such as text in an `int` or `NULL` in a primitive, fails the row with a
`MappingException`. Its message contains the property, and the column when the value cannot be read.

## Values

Each column is read as the type of its property:

| Property | Column is read |
|---|---|
| `Instant`, `OffsetDateTime`, `ZonedDateTime`, `OffsetTime` | in the zone of the mapping, see below |
| `LocalDateTime`, `LocalDate`, `LocalTime` | as stored; from a column with zone, as its instant in the zone of the mapping |
| a record, bean, map or collection | parsed as JSON from a `json` or `jsonb` column, or from text that starts with `{` or `[` |
| any other type but `String`, from a `json` or `jsonb` column | parsed as JSON |
| everything else | with the [default mapper](./configuration.md#default-mappers) of the type, else `getObject` |

SQL arrays become lists. Text that does not look like JSON stays text, so a class Jackson builds from a string, through
a `@JsonCreator` or a single `String` constructor, keeps working.

### Time zones

A `JacksonMapping` reads and writes time values in UTC. Set another zone with `withZone(ZoneId)`; the zone of the JVM
is never used. A column without zone holds the wall clock time in that zone. A column with zone keeps the instant, and
it comes back in the zone of the mapping.

```java
JacksonMapping berlin = JacksonMapping.create(objectMapper).withZone(ZoneId.of("Europe/Berlin"));
```

- MariaDB and MySQL store a `TIMESTAMP` column relative to the session zone. Run the session in UTC, see
  [Time zones](../queries/results.md#time-zones), and keep the mapping in the session zone for such columns.
- SQLite stores a timestamp that SADU writes as epoch milliseconds. A column that is not a date or time type reads
  those as the instant.
- A PostgreSQL `timetz` read into a `LocalTime` takes the time as the driver returns it.
- SQL arrays of time values, such as `timestamp[]` into a `List<Instant>`, are built by the driver in the zone of the
  JVM and are outside this.

## Converters per property

`@SaduConverter` sets the converter a property is read and written with. It takes a `ValueConverter` class with a
public constructor without arguments. The class must be public, and on the module path its package must be open or
exported to `de.chojo.sadu.queries`:

```java
public record Session(UUID id, @SaduConverter(InstantAsSeconds.class) Instant expires) {}
```

On a record component it reaches the field, the accessor and the constructor parameter; on a bean, annotate the field
or the getter. The annotation wins over everything else.

`de.chojo.sadu.queries.converter.standard` has classes for the [standard converters](../queries/results.md#value-converters):
`UuidAsBytes`, `UuidAsString`, `InstantAsMillis`, `InstantAsSeconds`, `InstantAsTimestamp`,
`OffsetDateTimeAsTimestamp`, `ZonedDateTimeAsTimestamp` and `OffsetTimeAsTime`. For your own, extend
`DelegatingConverter`:

```java
public final class ColorAsRgb extends DelegatingConverter<Color, Integer> {
    public ColorAsRgb() {
        super(ValueConverter.create(
                Adapter.create(PreparedStatement::setInt, Types.INTEGER, Color::getRGB),
                ValueReader.create(Color::new, Row::getInt, Row::getInt)));
    }
}
```

## Parameters from an object

`parameters(object)` turns the properties of an object into a [parameter source](../queries/parameters.md#parameters-from-an-object):

```java
User user = new User(1, "lilly", Instant.now());

Query.query("INSERT INTO users(id, user_name, created_at) VALUES (:id, :user_name, :created_at)")
        .single(Call.of().bind(jackson.parameters(user)))
        .insert();
```

The properties are the ones Jackson writes for the object: getters, fields and their `@JsonProperty` names. A `Map`
supplies its entries. Names match the same way as columns, so `:user_name` takes `userName`. Properties the query does
not use are skipped, and an explicit `bind` of the same name wins.

Values are written with the first of these that fits:

1. the converter of `@SaduConverter`;
2. an adapter set on the mapping for the type, see below;
3. `Instant`, `OffsetDateTime`, `ZonedDateTime` and `OffsetTime` in the zone of the mapping;
4. enums by their name; strings, numbers, booleans and `byte[]` with their standard adapters;
5. `LocalDate`, `LocalTime` and `LocalDateTime` as they are, with `setObject`;
6. records, beans, maps, collections and arrays as JSON text;
7. anything else, such as a `UUID`, with `setObject`.

`Optional` values are unwrapped first. An empty one is `null`.

JSON goes out as text. PostgreSQL needs a cast to store it in a `json` or `jsonb` column:

```sql
INSERT INTO users(id, settings) VALUES (:id, CAST(:settings AS jsonb))
```

### Adapters per type

`withAdapter` returns a copy of the mapping that writes a type with another adapter, for example binary UUID columns on
MariaDB and MySQL:

```java
JacksonMapping binaryIds = jackson.withAdapter(UUID.class, UUIDAdapter.AS_BYTES);
```

The adapter covers the type, its subtypes and its implementations, so `List.class` covers an `ArrayList`, and `int.class`
covers its boxed values. An adapter for the exact class of a value wins over one for a supertype. Reading is not
affected; use `@SaduConverter` to change both sides.
