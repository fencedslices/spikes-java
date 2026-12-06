package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.ModuleSlicing;
import org.springframework.modulith.test.ModuleTestExecution;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.context.transaction.TestTransaction;

/** Questions 2, 4 and 6: checkout's repository test with Modulith's module slicing. */
@DataJdbcTest
@ModuleSlicing
@Import(TestDatabase.class)
class OrderRepositoryTest {

    @Autowired
    OrderRepository orders;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ApplicationContext context;

    @Test
    void flywayRanOnlyCheckoutIntoItsOwnHistory() {
        System.out.println("S7 checkout @ModuleSlicing: " + TestDatabase.tables(jdbc) + " "
                + TestDatabase.history(jdbc, "flyway_schema_history_checkout"));
        assertThat(TestDatabase.tables(jdbc)).containsExactly("checkout_order", "flyway_schema_history_checkout");
        assertThat(TestDatabase.history(jdbc, "flyway_schema_history_checkout")).containsExactly("1 checkout order");
    }

    @Test
    void repositoryRunsOnTheContainerInATestTransaction() {
        assertThat(jdbc.queryForObject("SELECT version()", String.class)).startsWith("PostgreSQL 18");
        var saved = orders.save(new Order(null, 4250));
        assertThat(orders.findById(saved.id())).contains(saved);
        assertThat(TestTransaction.isFlaggedForRollback()).isTrue();
    }

    @AfterTransaction
    void rowsAreRolledBack() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM checkout_order", Long.class)).isZero();
    }

    @Test
    void dataJdbcFilterStillExcludesTheService() {
        assertThat(context.getBeanNamesForType(ModuleTestExecution.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(OrderRepository.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(Checkout.class)).isEmpty();
    }
}
