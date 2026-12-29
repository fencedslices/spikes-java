package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import example.shop.TestPaymentApplication;
import example.shop.checkout.OrderPlaced;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.events.core.EventPublicationRepository;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;

/** Payment alone: the event table comes from shared-schema's __root migration, in another jar. */
@ApplicationModuleTest
class PaymentModuleTest {

    @Autowired
    ChargeRepository charges;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ApplicationContext context;

    @Test
    void detectsPaymentAndCheckoutMadeOfCheckoutApi() {
        var modules = ApplicationModules.of(TestPaymentApplication.class);
        assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder("checkout", "payment");
        modules.verify();
    }

    @Test
    void startsTheEventRegistryWithoutItsSchemaScript() {
        assertThat(context.getBeansOfType(EventPublicationRepository.class)).isNotEmpty();
        assertThat(context.containsBean("databaseSchemaInitializer")).isFalse();
    }

    @Test
    void handledEventIsRecordedInTheRootEventTable(Scenario scenario) {
        scenario.publish(new OrderPlaced(7, 4250))
                .andWaitForStateChange(() -> charges.findByOrderId(7))
                .andVerify(charge -> assertThat(charge).isPresent());

        var history = jdbc.queryForList(
                "SELECT version || ' ' || description FROM flyway_schema_history ORDER BY installed_rank", String.class);
        var completed = jdbc.queryForObject(
                "SELECT count(*) FROM event_publication WHERE completion_date IS NOT NULL", Long.class);
        System.out.println("payment alone: root history " + history + ", completed publications " + completed);
        assertThat(history).containsExactly("1 event publication");
        assertThat(completed).isEqualTo(1);
    }
}
