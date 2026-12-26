package example.foreign.payment;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import example.sharedschema.RepositoryStatements;
import example.shop.TestPaymentApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.annotation.Id;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.data.repository.Repository;
import org.springframework.test.context.ContextConfiguration;

/** Payment filters its charges by a sub-query on checkout's orders. */
@DataJdbcTest
@Import(RepositoryStatements.class)
@ContextConfiguration(classes = {TestPaymentApplication.class, ForeignSubQueryTest.OnlyThisRepository.class})
class ForeignSubQueryTest {

    // Only this case's repository, in place of payment's own. These classes lie outside example.shop,
    // so starting payment alone does not pick them up.
    @TestConfiguration
    @EnableJdbcRepositories(considerNestedRepositories = true,
            includeFilters = @Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ChargesOfCustomer.class))
    static class OnlyThisRepository {
    }

    @Table("payment_charge")
    record Payment(@Id Long id, long orderId) {
    }

    interface ChargesOfCustomer extends Repository<Payment, Long> {

        @Query("""
                SELECT order_id FROM payment_charge
                WHERE order_id IN (SELECT id FROM checkout_order WHERE customer = :customer)""")
        List<Long> chargedOrdersOf(String customer);
    }

    @Autowired
    RepositoryStatements statements;

    @Autowired
    ApplicationContext context;

    @Test
    void theCheckFails() {
        assertThatThrownBy(() -> statements.check(context))
                .isInstanceOf(AssertionError.class)
                .hasMessage("ChargesOfCustomer.chargedOrdersOf: ERROR: relation \"checkout_order\" does not exist");
    }
}
