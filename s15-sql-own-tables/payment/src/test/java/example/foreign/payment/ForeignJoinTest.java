package example.foreign.payment;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

/** Payment joins its charges with checkout's orders. */
@DataJdbcTest
@Import(RepositoryStatements.class)
@ContextConfiguration(classes = {TestPaymentApplication.class, ForeignJoinTest.OnlyThisRepository.class})
class ForeignJoinTest {

    // Only this case's repository, in place of payment's own. These classes lie outside example.shop,
    // so starting payment alone does not pick them up.
    @TestConfiguration
    @EnableJdbcRepositories(considerNestedRepositories = true,
            includeFilters = @Filter(type = FilterType.ASSIGNABLE_TYPE, classes = ChargesWithCustomer.class))
    static class OnlyThisRepository {
    }

    @Table("payment_charge")
    record Payment(@Id Long id, long orderId) {
    }

    interface ChargesWithCustomer extends Repository<Payment, Long> {

        @Query("""
                SELECT c.customer FROM payment_charge p
                JOIN checkout_order c ON c.id = p.order_id
                WHERE p.id = :chargeId""")
        String customerOfCharge(long chargeId);
    }

    @Autowired
    RepositoryStatements statements;

    @Autowired
    ApplicationContext context;

    @Test
    void theCheckFails() {
        assertThatThrownBy(() -> statements.check(context))
                .isInstanceOf(AssertionError.class)
                .hasMessage("ChargesWithCustomer.customerOfCharge: ERROR: relation \"checkout_order\" does not exist");
    }
}
