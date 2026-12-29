package example.shop;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import example.sharedschema.TestDatabase;
import example.shop.checkout.Checkout;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.config.ScheduledTaskHolder;

/** Cross-slice: the whole application, its schema rules, the shared __root migration and the imported checkout.yml. */
@SpringBootTest
@Import(TestDatabase.class)
class FullStartTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Checkout checkout;

    @Autowired
    ScheduledTaskHolder scheduled;

    @Autowired
    ApplicationContext context;

    @Test
    void everyTableBelongsToASliceOrToTheSharedEventTable() {
        var tables = jdbc.queryForList(
                "SELECT tablename FROM pg_tables WHERE schemaname = current_schema() ORDER BY 1", String.class);
        System.out.println("app tables: " + tables);
        assertThat(tables).filteredOn(table -> !table.matches("(flyway_schema_history|event_publication|checkout_|payment_).*"))
                .isEmpty();
        assertThat(tables).contains("event_publication");
        assertThat(jdbc.queryForList("""
                SELECT c.conname FROM pg_constraint c
                JOIN pg_class s ON s.oid = c.conrelid JOIN pg_class t ON t.oid = c.confrelid
                WHERE c.contype = 'f' AND s.relnamespace = current_schema()::regnamespace
                  AND split_part(s.relname, '_', 1) <> split_part(t.relname, '_', 1)
                """, String.class)).isEmpty();
    }

    @Test
    void schedulesTheResubmitJob() {
        assertThat(scheduled.getScheduledTasks()).extracting(task -> task.getTask().toString())
                .contains("example.shop.FailedPublicationsJob.resubmit");
        assertThat(context.getBeansOfType(ThreadPoolTaskScheduler.class)).as("Spring Boot's scheduler").isNotEmpty();
    }

    @Test
    void theApplicationsValueWinsOverTheImportedFile() {
        assertThat(jdbc.getMaxRows()).isEqualTo(1000);
    }

    @Test
    void anOrderReachesPaymentAndItsPublicationCompletes() {
        var orderId = checkout.placeOrder(4250);
        Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.queryForObject(
                "SELECT count(*) FROM event_publication WHERE completion_date IS NOT NULL", Long.class) == 1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM payment_charge WHERE order_id = ?", Long.class, orderId))
                .isEqualTo(1);
        assertThat(jdbc.queryForList(
                "SELECT version || ' ' || description FROM flyway_schema_history ORDER BY installed_rank", String.class))
                .containsExactly("1 event publication");
    }
}
