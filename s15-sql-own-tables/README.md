# s15: The build fails when a slice uses another slice's tables

Run on 2026-12-26 and 2026-12-28, macOS, JDK 25.0.2, Docker 29.5.2.

## Question

Can the build fail when a slice reads or writes another slice's tables, without a person checking?

**Result: works for the SQL of Spring Data JDBC repositories and for `JdbcTemplate` calls that a test runs**, with the limits under "What still escapes". It needs one shared test helper and one data test per slice. It needs no list of tables.

## Where the question comes from

No research note. Spike `s12-only-events-cross` found that neither Spring Modulith nor the Gradle module layout sees SQL between slices, so it was left to review (2026-12).

## How it works

1. A slice's data test database holds the shared `event_publication` table and the slice's own tables, made by the slice's own migrations. Another slice's table does not exist there.
2. The shared helper `RepositoryStatements` is imported into a `@DataJdbcTest`. It puts a stand-in in front of the `NamedParameterJdbcTemplate` and the `JdbcTemplate` that records SQL instead of running it.
3. It calls every method of every repository once with placeholder arguments: CRUD methods, derived queries, `@Query`, `@Modifying @Query` and hand-written methods, of repositories that extend `Repository` or are annotated `@RepositoryDefinition`. A generated key holder gets a placeholder key, and a `Pageable` asks for the second page, so that a `Page` also counts.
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

The check also fails, rather than pass without having looked, when a method records no statement, when a method throws while being recorded, and when the context has no repository (`UncheckedMethodsTest`). It fails too when the helper has no placeholder for a parameter type (**manual try**, 2026-12-26, with a `UUID` parameter).

`JdbcTemplate` and `JdbcClient` stay allowed. Code that uses them outside a repository fails when a test runs it.

## Layout

| Module | Main | Test |
|---|---|---|
| `shared-schema` (not a slice) | `db/migration/__root/V1__event_publication.sql` | test fixtures: `TestDatabase` (PostgreSQL in Testcontainers), `RepositoryStatements` |
| `checkout` | `Order` with its `OrderLine` list (tables `checkout_order`, `checkout_order_line`), `OrderRepository`, migration | `TestCheckoutApplication`, `CheckoutStatementsTest`, `CheckoutTablesTest` |
| `payment` | `Charge` with an embedded `Money` (table `payment_charge`), `ChargeRepository` with the hand-written `ChargeInserts`, migration | `TestPaymentApplication`, `PaymentStatementsTest`, `PaymentTablesTest`, `ForeignJdbcTemplateTest`; in `example.foreign.payment`: `ForeignTablesTest`, `UncheckedMethodsTest` |

The repositories in `example.foreign.payment` lie outside `example.shop`, so that a slice started alone does not scan them.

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
| Methods that return `long` or `boolean`, derived and `@Query` | `PaymentStatementsTest` |
| A `Page` with its count, and a `Slice` | `PaymentStatementsTest` (`findByAmountCurrency`, `findByAmountAmountCents`) |
| A hand-written insert that reads its `GeneratedKeyHolder` | `PaymentStatementsTest` (`insert`) |
| Hand-written inserts and updates with `?` parameters through `JdbcClient` | `PaymentStatementsTest` (`insertByPosition`, `changeAmount`) |
| Enum, `UUID`, `Instant`, `Sort` and `Pageable` parameters | `PaymentStatementsTest` |
| A one-to-many aggregate: the order and its lines | `CheckoutStatementsTest` |

These tests show that the statements are recorded and prepared. They do not run them.

### Another slice's table fails

`ForeignTablesTest` checks six repositories in payment and asserts the whole message, one line for each method, each ending in `: ERROR: relation "checkout_order" does not exist`:

| Case | Method named |
|---|---|
| A `@Query` that reads `checkout_order` | `CustomerLookup.customerOf` |
| A class mapped with `@Table("checkout_order")` | `OrderViews.findById` |
| A join over both slices' tables | `ChargesWithCustomer.customerOfCharge` |
| A sub-query on a foreign table | `ChargesOfCustomer.chargedOrdersOf` |
| A repository declared by `@RepositoryDefinition` | `OrderCustomers.customerFor` |
| A hand-written update with `?` parameters through `JdbcClient` | `CustomerChanges.rename` |

`ForeignJdbcTemplateTest` runs a `JdbcTemplate` call on `checkout_order`. It fails with `PreparedStatementCallback; bad SQL grammar [SELECT customer FROM checkout_order WHERE id = ?]`, root cause `ERROR: relation "checkout_order" does not exist` with `Position: 22`.

### Starting the slice alone does not find a foreign table

**Manual try**, 2026-12-26: with a record mapped with `@Table("checkout_order")` and a `CrudRepository` for it added to payment's main code, `TestPaymentApplication`, started alone through a temporary `JavaExec` task on the test class path, ran both migrations, logged `Started TestPaymentApplication` and exited with code 0, because Spring Data JDBC does not compare its classes with the database at start-up.

## What still escapes

- **SQL built while the program runs**, in `JdbcTemplate` or `JdbcClient` code: only the statements that a test runs are checked. For a repository method, only the SQL made for the placeholder arguments is checked.
- **SQL in separate files** that code loads and runs: the same, only when a test runs it.
- **Reads of the shared event table.** `event_publication` is in every slice's database.
- **A slice without this test.** Nothing here fails when a slice has no such test.
- **A child table that only a read reaches.** The stand-in returns no rows, so the select for an aggregate's child list is never made. `save` and `delete` methods cover the child table; a repository with only read methods over such an aggregate does not. A payment aggregate with a child list mapped to `checkout_order_line` and only `findById` passed the check (**manual try**, 2026-12-26).

## What is not proven, and what to expect

- **Parameters without a known type.** The check prepares a statement without parameter types, so it fails where PostgreSQL cannot infer one, and the statement needs a `CAST` (**manual try**, 2026-12-28): `:currency IS NULL OR …` (`could not determine data type of parameter $1`), `:a + :b` (`operator is not unique`), `date_trunc('day', :t)` (`function date_trunc(unknown, unknown) is not unique`).
- **Branches that the placeholders do not reach**, for example an `if` in a hand-written method, are not seen.
- **A method that records only some of its statements**, for example after a Spring upgrade, passes: the guard fails only a method that records none.
- **Parameter types.** The helper makes placeholders for `long`, `int`, `String`, `UUID`, `Instant`, enums, `Sort`, `Pageable`, `List`, `Iterable` and records. A repository with another type, such as `boolean`, `BigDecimal`, `Set` or a class that is not a record, fails the check until the helper gets a placeholder for it.
- **A hand-written statement creator.** A lambda `PreparedStatementCreator` passed to `JdbcTemplate` carries no SQL text, so it is not recorded: it runs, and the check fails with `no statement recorded` (**manual try**, 2026-12-28). The creators that `JdbcClient` makes for `?` parameters carry their SQL and are recorded.
- **`batchUpdate`.** A hand-written repository method that calls it with a `List` or a setter is expected to fail the check (read from the code, not tried).
- **Not tried:** projections, Query by Example, streams, `@Version`, sequences.

## Own code

Non-blank lines: the helper `RepositoryStatements` 242 (with comments and imports); the slices' classes and migrations 151; the build files and settings 97. Each slice needs one test of about ten lines.

## Recommendation

Take it into the blueprint, with the helper in the shared test fixtures, as this rule:

> 12. **A slice reads and writes only its own tables.** Its data tests run on a database that holds its own migrations and the shared event table, and nothing else; every statement it writes for `JdbcTemplate` or `JdbcClient` is run by one of them. *Checked by* the slice's data test `<Slice>StatementsTest`, which runs `RepositoryStatements.check` on its repositories, and by review for what that cannot see: reads of the event table, SQL built at run time, and that the slice has the test and its statements are run.
