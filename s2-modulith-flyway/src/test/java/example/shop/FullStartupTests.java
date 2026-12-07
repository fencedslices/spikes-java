package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

/** The whole application against PostgreSQL. */
@SpringBootTest
@Import(PostgresContainer.class)
class FullStartupTests {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void everySliceGetsItsOwnHistoryAndItsV1Runs() {
        var tables = Schema.tables(jdbc);
        System.out.println("S2 tables after full startup: " + tables);

        assertThat(tables).containsExactlyInAnyOrder(
                "flyway_schema_history", "event_publication",
                "flyway_schema_history_checkout", "checkout_order",
                "flyway_schema_history_payment", "payment_charge",
                "flyway_schema_history_shipping", "shipping_shipment");

        // __root runs with Boot's own settings on the empty schema; each module's Flyway is set up by
        // Spring Modulith with baselineOnMigrate=true and baselineVersion=0, so it writes a baseline row first.
        assertThat(Schema.history(jdbc, "flyway_schema_history")).containsExactly("1 event publication");
        assertThat(Schema.history(jdbc, "flyway_schema_history_checkout"))
                .containsExactly("0 << Flyway Baseline >>", "1 checkout order");
        assertThat(Schema.history(jdbc, "flyway_schema_history_payment"))
                .containsExactly("0 << Flyway Baseline >>", "1 payment charge");
        assertThat(Schema.history(jdbc, "flyway_schema_history_shipping"))
                .containsExactly("0 << Flyway Baseline >>", "1 shipping shipment");
    }

    @Test
    void aMigrationFolderWithNoMatchingModuleIsSkippedSilently() {
        assertThat(new ClassPathResource("db/migration/billing/V1__billing_invoice.sql").exists()).isTrue();
        assertThat(Schema.tables(jdbc)).doesNotContain("billing_invoice", "flyway_schema_history_billing");
    }
}
