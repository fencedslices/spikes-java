package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * After all migrations, no foreign key may link tables of
 * two slices, and every table must carry a slice prefix. Reads pg_catalog, not information_schema,
 * which hides tables the current role does not own.
 */
@SpringBootTest
@Import(PostgresContainer.class)
class CatalogueTests {

    static final List<String> SLICES = ApplicationModules.of(ShopApplication.class).stream()
            .map(module -> module.getIdentifier().toString())
            .toList();

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    @Test
    void migratedSchemaHasNoViolations() {
        assertThat(violations()).isEmpty();
    }

    /** PostgreSQL DDL is transactional: the bad tables exist only inside a transaction that is rolled back. */
    @Test
    void catchesCrossSliceForeignKeyAndUnprefixedTable() {
        var found = new TransactionTemplate(transactions).execute(status -> {
            status.setRollbackOnly();
            jdbc.execute("""
                    CREATE TABLE payment_refund (
                        id UUID PRIMARY KEY,
                        order_id UUID NOT NULL REFERENCES checkout_order (id))
                    """);
            jdbc.execute("CREATE TABLE refund_note (id UUID PRIMARY KEY)");
            return violations();
        });
        System.out.println("S2 catalogue violations found: " + found);

        assertThat(found).containsExactlyInAnyOrder(
                "foreign key payment_refund_order_id_fkey links payment_refund to checkout_order",
                "table refund_note has no slice prefix");
        assertThat(violations()).isEmpty();
    }

    List<String> violations() {
        var result = new ArrayList<String>();
        result.addAll(jdbc.queryForList("""
                SELECT 'foreign key ' || c.conname || ' links ' || s.relname || ' to ' || t.relname
                FROM pg_constraint c
                JOIN pg_class s ON s.oid = c.conrelid
                JOIN pg_class t ON t.oid = c.confrelid
                JOIN pg_namespace n ON n.oid = s.relnamespace
                WHERE c.contype = 'f'
                  AND n.nspname = current_schema()
                  AND split_part(s.relname, '_', 1) <> split_part(t.relname, '_', 1)
                """, String.class));
        for (var table : Schema.tables(jdbc)) {
            var allowed = table.startsWith("flyway_schema_history") || table.startsWith("event_publication")
                    || SLICES.stream().anyMatch(slice -> table.startsWith(slice + "_"));
            if (!allowed) {
                result.add("table " + table + " has no slice prefix");
            }
        }
        return result;
    }
}
