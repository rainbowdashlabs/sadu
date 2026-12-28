/*
 *     SPDX-License-Identifier: LGPL-3.0-or-later
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.sadu.jackson;

import com.fasterxml.jackson.annotation.JsonCreator;
import de.chojo.sadu.mapper.MapperConfig;
import de.chojo.sadu.mapper.RowMapperRegistry;
import de.chojo.sadu.mapper.exceptions.MappingException;
import de.chojo.sadu.mapper.rowmapper.RowMapper;
import de.chojo.sadu.queries.api.call.Call;
import de.chojo.sadu.queries.api.call.adapter.Adapter;
import de.chojo.sadu.queries.api.configuration.QueryConfiguration;
import de.chojo.sadu.queries.api.parameter.ParameterSource;
import de.chojo.sadu.queries.call.adapter.StandardAdapter;
import de.chojo.sadu.queries.converter.SaduConverter;
import de.chojo.sadu.queries.converter.standard.InstantAsSeconds;
import de.chojo.sadu.queries.exception.IllegalQueryParameterException;
import de.chojo.sadu.queries.exception.WrappedQueryExecutionException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import tools.jackson.databind.json.JsonMapper;

import java.sql.PreparedStatement;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The cases every database has to pass. A database test creates the account table with its own types and inserts the
 * rows with literals, so the stored values do not depend on sadu's writers.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class JacksonMappingContract {

    private DataSource dataSource;
    protected QueryConfiguration query;
    protected JacksonMapping mapping;

    /** Starts the database and returns its data source. */
    abstract DataSource start() throws Exception;

    /** Stops the database. */
    abstract void stop();

    /** The default mappers of the database. */
    abstract List<RowMapper<?>> defaultMappers();

    /**
     * The statement creating the account table with id, user_name, created_at, local_created_at, day, at_time, status
     * and score.
     */
    abstract String createTable();

    private static final Instant STAMP = Instant.parse("2024-07-01T10:15:30Z");

    /** The fraction of a second the database keeps, as digits. */
    String fraction() {
        return "123456";
    }

    Instant created() {
        return Instant.parse("2024-07-01T10:15:30.%sZ".formatted(fraction()));
    }

    LocalDateTime localCreated() {
        return LocalDateTime.parse("2024-07-01T10:15:30.%s".formatted(fraction()));
    }

    @BeforeAll
    void startDatabase() throws Exception {
        dataSource = start();
    }

    @AfterAll
    void stopDatabase() {
        stop();
    }

    @BeforeEach
    void setUp() {
        mapping = JacksonMapping.create(JsonMapper.builder().build());
        query = configure(mapping);
        query.query("DROP TABLE IF EXISTS account").single().update();
        query.query(createTable()).single().update();
        query.query("DROP TABLE IF EXISTS extra").single().update();
        query.query("CREATE TABLE extra(id INTEGER, at BIGINT, meta TEXT)")
                .single()
                .update();
        query.query(
                        "INSERT INTO account(id, user_name, created_at, local_created_at, day, at_time, status, score) VALUES (1, 'lilly', '%1$s', '%1$s', '2024-07-01', '10:15:30', 'ACTIVE', NULL)"
                                .formatted("2024-07-01 10:15:30." + fraction()))
                .single()
                .insert();
    }

    protected QueryConfiguration configure(JacksonMapping mapping) {
        return QueryConfiguration.builder(dataSource)
                .setRowMapperRegistry(
                        new RowMapperRegistry().register(defaultMappers()).fallback(mapping))
                .setThrowExceptions(true)
                .build();
    }

    @Test
    void mapsARecordThroughItsConstructor() {
        Account account = first("SELECT * FROM account", Account.class).orElseThrow();

        assertEquals(
                new Account(
                        1,
                        "lilly",
                        created(),
                        localCreated(),
                        LocalDate.parse("2024-07-01"),
                        Account.Status.ACTIVE,
                        null),
                account);
    }

    @Test
    void mapsABeanThroughItsSetters() {
        AccountBean bean =
                first("SELECT id, user_name FROM account", AccountBean.class).orElseThrow();

        assertEquals(1, bean.getId());
        assertEquals("lilly", bean.getUserName());
    }

    @Test
    void usesTheJacksonNameOfAProperty() {
        assertEquals(
                new Renamed("lilly"),
                first("SELECT user_name FROM account", Renamed.class).orElseThrow());
    }

    @Test
    void leavesPropertiesWithoutColumnEmptyAndIgnoresOtherColumns() {
        Account account = first("SELECT id, user_name, 42 AS unused FROM account", Account.class)
                .orElseThrow();

        assertEquals(1, account.id());
        assertEquals("lilly", account.userName());
        assertNull(account.createdAt());
    }

    @Test
    void readsTimestampsWithoutZoneInTheZoneOfTheMapping() {
        ZoneId tokyo = ZoneId.of("Asia/Tokyo");
        query = configure(mapping.withZone(tokyo));

        Account account = first("SELECT id, created_at, local_created_at FROM account", Account.class)
                .orElseThrow();

        assertEquals(localCreated().atZone(tokyo).toInstant(), account.createdAt());
        assertEquals(localCreated(), account.localCreatedAt());
    }

    @Test
    void aStrictConfigurationNeedsAColumnForEveryProperty() {
        var thrown = assertThrows(
                WrappedQueryExecutionException.class,
                () -> query.query("SELECT id, user_name FROM account")
                        .single()
                        .mapAs(Account.class, new MapperConfig().strict())
                        .first());

        assertCausedByMappingException(thrown);
    }

    @Test
    void doesNotMapAClassWithoutMatchingColumns() {
        var thrown = assertThrows(
                WrappedQueryExecutionException.class, () -> first("SELECT 42 AS unused FROM account", Account.class));

        assertCausedByMappingException(thrown);
    }

    static void assertCausedByMappingException(Throwable thrown) {
        for (Throwable cause = thrown; cause != null; cause = cause.getCause()) {
            if (cause instanceof MappingException) return;
        }
        throw new AssertionError("No MappingException in the causes of " + thrown, thrown);
    }

    @Test
    void theTestsRunInTheExpectedJvmZone() {
        assertEquals(
                System.getProperty("sadu.expectedZone"), ZoneId.systemDefault().getId());
    }

    @Test
    void readsOffsetAndZonedValuesAndTimesOfDay() {
        Moments moments = first(
                        "SELECT created_at, local_created_at, at_time, at_time AS offset_time FROM account",
                        Moments.class)
                .orElseThrow();

        assertEquals(created().atOffset(ZoneOffset.UTC), moments.createdAt());
        assertEquals(created().atZone(ZoneOffset.UTC), moments.localCreatedAt());
        assertEquals(LocalTime.parse("10:15:30"), moments.atTime());
        assertEquals(OffsetTime.parse("10:15:30Z"), moments.offsetTime());
    }

    @Test
    void readsTheDateOfATimestampColumn() {
        assertEquals(
                LocalDate.parse("2024-07-01"),
                first("SELECT local_created_at AS day FROM account", Account.class)
                        .orElseThrow()
                        .day());
    }

    @Test
    void parsesJsonFromTextForAnObjectProperty() {
        WithMeta withMeta = first("SELECT '{\"title\": \"hello\", \"pages\": 3}' AS meta", WithMeta.class)
                .orElseThrow();

        assertEquals(new WithMeta(new Meta("hello", 3)), withMeta);
    }

    @Test
    void reusesTheCacheOnlyForTheSameColumns() {
        assertEquals(
                new Account(1, "lilly", null, null, null, null, null),
                first("SELECT id, user_name FROM account", Account.class).orElseThrow());
        assertEquals(
                created(),
                first("SELECT * FROM account", Account.class).orElseThrow().createdAt());
        assertEquals(
                1,
                query.query("SELECT id, user_name FROM account")
                        .single()
                        .mapAs(AccountBean.class, new MapperConfig().strict())
                        .first()
                        .orElseThrow()
                        .getId());
        assertThrows(
                WrappedQueryExecutionException.class,
                () -> query.query("SELECT id, user_name, day FROM account")
                        .single()
                        .mapAs(AccountBean.class, new MapperConfig().strict())
                        .first());
        assertThrows(
                WrappedQueryExecutionException.class, () -> first("SELECT 42 AS unused FROM account", Account.class));
        assertEquals(
                1, first("SELECT id FROM account", Account.class).orElseThrow().id());
    }

    @Test
    void buildsAValueFromTextThroughItsStringCreator() {
        WithEmail withEmail =
                first("SELECT user_name AS email FROM account", WithEmail.class).orElseThrow();

        assertEquals(new WithEmail(Email.of("lilly")), withEmail);
    }

    @Test
    void matchesAColumnThroughAnAlias() {
        Account account = query.query("SELECT id, user_name AS shown_name FROM account")
                .single()
                .mapAs(Account.class, new MapperConfig().addAlias("user_name", "shown_name"))
                .first()
                .orElseThrow();

        assertEquals("lilly", account.userName());
    }

    @Test
    void failsTheRowForNullInAPrimitive() {
        assertCausedByMappingException(assertThrows(
                WrappedQueryExecutionException.class,
                () -> first("SELECT NULL AS id, user_name FROM account", Account.class)));
    }

    @Test
    void failsTheRowForTextInANumber() {
        assertCausedByMappingException(assertThrows(
                WrappedQueryExecutionException.class, () -> first("SELECT 'abc' AS id FROM account", Account.class)));
    }

    @Test
    void failsTheRowForAValueOfTheWrongType() {
        assertCausedByMappingException(assertThrows(
                WrappedQueryExecutionException.class,
                () -> first("SELECT 'not a date' AS day FROM account", Account.class)));
        assertCausedByMappingException(assertThrows(
                WrappedQueryExecutionException.class, () -> first("SELECT '{broken' AS meta", WithMeta.class)));
    }

    @Test
    void bindsThePropertiesOfARecord() {
        Account account = new Account(
                2, "mira", created(), localCreated(), LocalDate.parse("2024-07-02"), Account.Status.BLOCKED, null);

        insertAccount(mapping.parameters(account));

        assertEquals(
                account,
                first("SELECT * FROM account WHERE id = 2", Account.class).orElseThrow());
    }

    @Test
    void bindsTheGettersOfABean() {
        AccountBean bean = new AccountBean();
        bean.setId(3);
        bean.setUserName("bean");

        query.query("INSERT INTO account(id, user_name) VALUES (:id, :user_name)")
                .single(Call.of().bind(mapping.parameters(bean)))
                .insert();

        assertEquals(
                "bean",
                first("SELECT user_name FROM account WHERE id = 3", Account.class)
                        .orElseThrow()
                        .userName());
    }

    @Test
    void anExplicitBindWinsOverTheObject() {
        query.query("INSERT INTO account(id, user_name) VALUES (:id, :user_name)")
                .single(Call.of()
                        .bind(mapping.parameters(Map.of("id", 4, "user_name", "from the map")))
                        .bind("user_name", "explicit"))
                .insert();

        assertEquals(
                "explicit",
                first("SELECT user_name FROM account WHERE id = 4", Account.class)
                        .orElseThrow()
                        .userName());
    }

    @Test
    void skipsUnusedEntriesAndFailsForAMissingOne() {
        query.query("INSERT INTO account(id, user_name) VALUES (:id, :user_name)")
                .single(Call.of().bind(mapping.parameters(Map.of("id", 5, "user_name", "map", "unused", true))))
                .insert();
        assertEquals(
                5,
                first("SELECT id FROM account WHERE id = 5", Account.class)
                        .orElseThrow()
                        .id());

        assertThrows(
                IllegalQueryParameterException.class,
                () -> query.query("INSERT INTO account(id, user_name) VALUES (:id, :user_name)")
                        .single(Call.of().bind(mapping.parameters(Map.of("id", 6))))
                        .insert());
    }

    @Test
    void writesTimeValuesInTheZoneOfTheMapping() {
        JacksonMapping tokyo = mapping.withZone(ZoneId.of("Asia/Tokyo"));
        Account account = new Account(7, "tokyo", created(), localCreated(), null, null, null);

        insertAccount(tokyo.parameters(account));

        QueryConfiguration inTokyo = configure(tokyo);
        assertEquals(
                account,
                inTokyo.query("SELECT * FROM account WHERE id = 7")
                        .single()
                        .mapAs(Account.class)
                        .first()
                        .orElseThrow());
        assertStoredInTheZoneOfTheMapping(first("SELECT created_at FROM account WHERE id = 7", Account.class)
                .orElseThrow()
                .createdAt());
    }

    /**
     * Checks an instant written in Tokyo and read in UTC.
     *
     * @param readInUtc the instant read back in UTC
     */
    void assertStoredInTheZoneOfTheMapping(Instant readInUtc) {
        assertEquals(created().plus(Duration.ofHours(9)), readInUtc);
    }

    @Test
    void writesAndReadsAPropertyWithItsConverter() {
        Stamped stamped = new Stamped(1, STAMP);

        query.query("INSERT INTO extra(id, at) VALUES (:id, :at)")
                .single(Call.of().bind(mapping.parameters(stamped)))
                .insert();

        assertEquals(stamped, first("SELECT id, at FROM extra", Stamped.class).orElseThrow());
        assertEquals(STAMP.getEpochSecond(), storedAt());
    }

    @Test
    void writesAndReadsABeanFieldWithItsConverter() {
        StampedBean bean = new StampedBean();
        bean.setId(1);
        bean.setAt(STAMP);

        query.query("INSERT INTO extra(id, at) VALUES (:id, :at)")
                .single(Call.of().bind(mapping.parameters(bean)))
                .insert();

        assertEquals(
                STAMP,
                first("SELECT id, at FROM extra", StampedBean.class)
                        .orElseThrow()
                        .getAt());
        assertEquals(STAMP.getEpochSecond(), storedAt());
    }

    @Test
    void writesATypeWithTheAdapterOfTheMapping() {
        query.query("INSERT INTO extra(id, at) VALUES (:id, :at)")
                .single(Call.of()
                        .bind(mapping.withAdapter(Instant.class, StandardAdapter.INSTANT_AS_SECONDS)
                                .parameters(new Unstamped(1, STAMP))))
                .insert();

        assertEquals(STAMP.getEpochSecond(), storedAt());
    }

    @Test
    void anAdapterForAPrimitiveOrASupertypeCoversItsValues() {
        Adapter<Integer> tenfold = Adapter.create(PreparedStatement::setInt, Types.INTEGER, (Integer id) -> id * 10);
        Adapter<Number> asSeconds =
                Adapter.create(PreparedStatement::setLong, Types.BIGINT, (Number at) -> at.longValue() / 1000);

        query.query("INSERT INTO extra(id, at) VALUES (:id, :at)")
                .single(Call.of()
                        .bind(mapping.withAdapter(int.class, tenfold)
                                .withAdapter(Number.class, asSeconds)
                                .parameters(Map.of("id", 2, "at", STAMP.toEpochMilli()))))
                .insert();

        assertEquals(
                20, first("SELECT id FROM extra", Account.class).orElseThrow().id());
        assertEquals(STAMP.getEpochSecond(), storedAt());
    }

    private long storedAt() {
        return first("SELECT at AS score FROM extra", Account.class)
                .orElseThrow()
                .score();
    }

    @Test
    void writesANestedObjectAsJson() {
        WithIdAndMeta row = new WithIdAndMeta(1, new Meta("hello", 3));

        query.query("INSERT INTO extra(id, meta) VALUES (:id, :meta)")
                .single(Call.of().bind(mapping.parameters(row)))
                .insert();

        assertEquals(
                row, first("SELECT id, meta FROM extra", WithIdAndMeta.class).orElseThrow());
    }

    private void insertAccount(ParameterSource source) {
        query.query(
                        "INSERT INTO account(id, user_name, created_at, local_created_at, day, status, score) VALUES (:id, :user_name, :created_at, :local_created_at, :day, :status, :score)")
                .single(Call.of().bind(source))
                .insert();
    }

    protected <T> Optional<T> first(String sql, Class<T> clazz) {
        return query.query(sql).single().mapAs(clazz).first();
    }

    /**
     * Offset and zoned values and times of day.
     *
     * @param createdAt      a timestamp as an offset date time
     * @param localCreatedAt a timestamp as a zoned date time
     * @param atTime         a time as a local time
     * @param offsetTime     a time as an offset time
     */
    public record Moments(
            OffsetDateTime createdAt, ZonedDateTime localCreatedAt, LocalTime atTime, OffsetTime offsetTime) {}

    /**
     * A value Jackson builds from a string.
     *
     * @param address the address
     */
    public record Email(String address) {
        @JsonCreator
        static Email of(String address) {
            return new Email(address);
        }
    }

    /**
     * A row with a value built from a string.
     *
     * @param email the value
     */
    public record WithEmail(Email email) {}

    /**
     * A row whose instant is stored as epoch seconds through its converter.
     *
     * @param id the id
     * @param at the instant
     */
    public record Stamped(
            int id, @SaduConverter(InstantAsSeconds.class) Instant at) {}

    /**
     * A row whose instant has no converter.
     *
     * @param id the id
     * @param at the instant
     */
    public record Unstamped(int id, Instant at) {}

    /**
     * A row with an id and a JSON object.
     *
     * @param id   the id
     * @param meta the object
     */
    public record WithIdAndMeta(int id, Meta meta) {}

    /**
     * A JSON object.
     *
     * @param title the title
     * @param pages the page count
     */
    public record Meta(String title, int pages) {}

    /**
     * A row with a JSON object.
     *
     * @param meta the object
     */
    public record WithMeta(Meta meta) {}
}
