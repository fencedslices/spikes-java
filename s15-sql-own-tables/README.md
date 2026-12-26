# s15: The build fails when a slice uses another slice's tables

Run on 2026-12-26, macOS, JDK 25.0.2, Docker 29.5.2.

## Question

Can the build fail when a slice reads or writes another slice's tables, without a person checking?

**Result: works for the SQL of Spring Data JDBC repositories and for `JdbcTemplate` calls that a test runs**, with the limits under "What still escapes". It needs one shared test helper and one data test per slice. It needs no list of tables.

## Where the question comes from

No research note. Spike `s12-only-events-cross` found that neither Spring Modulith nor the Gradle module layout sees SQL between slices, so it was left to review (2026-12).

## How it works

1. A slice's data test database holds the shared `event_publication` table and the slice's own tables, made by the slice's own migrations. Another slice's table does not exist there.
2. The shared helper `RepositoryStatements` is imported into a `@DataJdbcTest`. It puts a stand-in in front of the `NamedParameterJdbcTemplate` (and the `JdbcTemplate` under it) that records SQL instead of running it.
3. It calls every method of every repository once with placeholder arguments: CRUD methods, derived queries, `@Query` and `@Modifying @Query`.
4. PostgreSQL prepares each recorded statement, without running it. A statement on a table that is not there fails with `relation "…" does not exist`.

A slice's test is this:

```java
@DataJdbcTest
@Import(RepositoryStatements.class)
class PaymentStatementsTest {
    @Autowired RepositoryStatements statements;
    @Autowired ApplicationContext context;

    @Test
    void everyStatementFitsPaymentsTables() {
        statements.check(context);
    }
}
```

The check also fails, rather than pass without having looked, when a method records no statement, when a method throws while being recorded, when the helper has no placeholder for a parameter type, and when the context has no repository. During this run it reported `no statement recorded` for `count` and `deleteAll` until the `JdbcTemplate` under the named one was recorded too (**manual try**, 2026-12-26).

`JdbcTemplate` and `JdbcClient` stay allowed. Their SQL is not recorded; it fails when a test runs it.

## Layout

| Module | Main | Test |
|---|---|---|
| `shared-schema` (not a slice) | `db/migration/__root/V1__event_publication.sql` | test fixtures: `TestDatabase` (PostgreSQL in Testcontainers), `RepositoryStatements` |
| `checkout` | `Order` with its `OrderLine` list (tables `checkout_order`, `checkout_order_line`), `OrderRepository`, migration | `TestCheckoutApplication`, `CheckoutStatementsTest`, `CheckoutTablesTest` |
| `payment` | `Charge` with an embedded `Money` (table `payment_charge`), `ChargeRepository`, migration | `TestPaymentApplication`, `PaymentStatementsTest`, `PaymentTablesTest`, `ForeignJdbcTemplateTest`; in `example.foreign.payment` the four repositories that must fail |

The repositories that must fail lie in `example.foreign.payment`, outside `example.shop`. Inside it, the component scan of a slice started alone would pick up their configuration classes. Each of these tests replaces payment's repositories with its own one.

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository |
| Java toolchain | 25 | The blueprint's Java version |
| Spring Boot | 4.2.0 | As in `s7-slice-tests` and `s8-slice-starts-alone` |
| Spring Modulith | 2.2.0 | The same |
| Spring Data JDBC | 4.2.0 | Managed by Spring Boot 4.2.0 |
| PostgreSQL image | `postgres:18-alpine` | The same as in `s8-slice-starts-alone` |

## Results

```
./gradlew --project-dir s15-sql-own-tables check
```

### The database holds only the slice's own tables

`PaymentTablesTest` and `CheckoutTablesTest` assert the complete list of tables of each slice's data test database.

### A slice's own statements pass

| Case | Test |
|---|---|
| CRUD methods, and a derived query with two parameters | `PaymentStatementsTest` |
| An embedded value | `PaymentStatementsTest` |
| A `@Query` with a common table expression | `PaymentStatementsTest` (`ordersChargedAtLeast`) |
| A `@Modifying` `INSERT … ON CONFLICT DO NOTHING` | `PaymentStatementsTest` (`chargeOnce`) |
| A one-to-many aggregate: the order and its lines | `CheckoutStatementsTest` |

These tests show that the statements are recorded and prepared. They do not run them.

### Another slice's table fails

| Case in payment | Test | Message |
|---|---|---|
| A `@Query` that reads `checkout_order` | `ForeignQueryTest` | `CustomerLookup.customerOf: ERROR: relation "checkout_order" does not exist` |
| A class mapped with `@Table("checkout_order")` | `ForeignTableTest` | `OrderViews.findById: ERROR: relation "checkout_order" does not exist` |
| A join over both slices' tables | `ForeignJoinTest` | `ChargesWithCustomer.customerOfCharge: ERROR: relation "checkout_order" does not exist` |
| A sub-query on a foreign table | `ForeignSubQueryTest` | `ChargesOfCustomer.chargedOrdersOf: ERROR: relation "checkout_order" does not exist` |
| A `JdbcTemplate` call on `checkout_order` | `ForeignJdbcTemplateTest` | `PreparedStatementCallback; bad SQL grammar [SELECT customer FROM checkout_order WHERE id = ?]`, root cause `ERROR: relation "checkout_order" does not exist` with `Position: 22` |

### Starting the slice alone does not find a foreign table

**Manual try**, 2026-12-26. A record mapped with `@Table("checkout_order")` and a `CrudRepository` for it were added to payment's main code, and payment was started alone:

```
./gradlew --project-dir s15-sql-own-tables :payment:runAlone --args='--spring.modulith.moments.enabled=false --spring.task.execution.pool.keep-alive=1s'
```

Spring Data found both repositories, the two migrations ran, the log said `Started TestPaymentApplication` and the exit code was 0. Spring Data JDBC does not compare its classes with the database at start-up, so the statement check is needed. The two classes were removed again. It stays manual because the classes would have to sit in payment's main code, where they break `PaymentStatementsTest`.

## What still escapes

- **SQL built while the program runs**, in `JdbcTemplate` or `JdbcClient` code: only the statements that a test runs are checked. For a repository method, only the SQL made for the placeholder arguments is checked.
- **SQL in separate files** that code loads and runs: the same, only when a test runs it.
- **Reads of the shared event table.** `event_publication` is in every slice's database.
- **A slice without this test.** Nothing here fails when a slice has no such test.
- **A child table that only a read reaches.** The stand-in returns no rows, so the select for an aggregate's child list is never made. `save` and `delete` methods cover the child table; a repository with only read methods over such an aggregate does not. A payment aggregate with a child list mapped to `checkout_order_line` and only `findById` passed the check (**manual try**, 2026-12-26).

## What is not proven, and what to expect

- **One false alarm.** `WHERE :currency IS NULL OR currency = :currency` fails the check with `could not determine data type of parameter $1`, because the parameter is prepared without a type. `WHERE CAST(:currency AS text) IS NULL OR …` passes (**manual try**, 2026-12-26).
- **Parameter types.** The helper makes placeholders for `long`, `int`, `String`, `List`, `Iterable` and records. A repository with another type, such as `UUID`, an enum, `Instant` or `Pageable`, fails the check until the helper gets a placeholder for it.
- **Not tried:** custom repository fragments, projections, Query by Example, streams, classes that are not records, `@Version`, sequences.

## Own code

Non-blank lines: the helper `RepositoryStatements` 210 (with comments and imports); the slices' classes and migrations 69; the build files and settings 107. Each slice needs one test of about ten lines.

## Recommendation

Take it into the blueprint, with the helper in the shared test fixtures. The blueprint's rules would get this text:

> A slice reads and writes only its own tables. A slice's data tests run on a database with the slice's own migrations and the shared event table, and nothing else.
> Every slice with a Spring Data repository has one data test that runs `RepositoryStatements.check`.
> Every statement written for `JdbcTemplate` or `JdbcClient` is run by a data test of its slice.
> Review covers what the build cannot see: reads of the event table, SQL built at run time, and that the two rules above are followed.
