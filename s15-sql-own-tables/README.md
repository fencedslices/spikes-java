# s15: A slice's own database already stops it reading another slice's tables

Run on 2026-12-28, macOS, JDK 25.0.2, Docker 29.5.2.

## Question

Can the build fail when a slice reads or writes another slice's tables, without a person checking?

No research note. Spike `s12-only-events-cross` found that neither Spring Modulith nor the Gradle module layout sees SQL between slices, so it was left to review (2026-12).

## Answer

**Works for every foreign query that a test runs, with no extra tool.** A slice's `@DataJdbcTest` runs on a database made from the slice's own migrations and the shared event table. Another slice's table is not there, so the query fails with `relation "checkout_order" does not exist`.

## Proof

`ForeignTableDataTest` in `payment` is an ordinary data test. `checkout` owns `checkout_order` through its migration, and `payment` does not depend on it. Each of these fails in the test:

- a `@Query` that reads `checkout_order`;
- a class mapped with `@Table("checkout_order")`, read with `findById`;
- a join of `payment_charge` with `checkout_order`;
- a `JdbcTemplate` call on `checkout_order`;
- a `@Modifying` `@Query` that updates `checkout_order`.

The test checks how the root message starts, `ERROR: relation "checkout_order" does not exist`; PostgreSQL adds the position in the statement after it.

```
./gradlew --project-dir s15-sql-own-tables check
```

`shared-schema` is not a slice. It holds the event table's migration and the PostgreSQL test container.

## Versions tried, and why

| What | Version | Why |
|---|---|---|
| Gradle | 9.9.3 | The shared wrapper of this repository |
| Java toolchain | 25 | The blueprint's Java version |
| Spring Boot | 4.2.0 | As in `s7-slice-tests` and `s8-slice-starts-alone` |
| Spring Modulith | 2.2.0 | The same |
| Spring Data JDBC | 4.2.0 | Managed by Spring Boot 4.2.0 |
| PostgreSQL image | `postgres:18-alpine` | As in `s8-slice-starts-alone` |

## What is not caught

- **A query that no test runs**, including a class mapped to a foreign table: nothing compares it with the database at start-up (**manual try**, 2026-12-26: a slice with such a class and its repository started).
- **Reads of the shared event table.** `event_publication` is in every slice's database.
- **A slice without data tests.**

## Tried and dropped

A shared helper that checked every repository method without a test for it: it recorded each method's SQL and had PostgreSQL prepare it, in about 230 lines of our own code. It worked, and was dropped for its cost. Commit `003563d` holds its last version.

- It needed a placeholder value for each parameter type a repository uses.
- It needed a `CAST` in statements where PostgreSQL cannot infer a parameter's type.
- It still missed branches that the placeholder values did not reach.

## Recommendation

Take no extra tool into the blueprint. The rulebook would get this wording:

> 12. **A slice reads and writes only its own tables.** *Checked by* the data tests that run, on a database with only its own tables; review that every repository method and `JdbcTemplate` statement has one.
