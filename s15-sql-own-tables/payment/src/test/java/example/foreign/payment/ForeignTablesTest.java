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
import org.springframework.data.repository.RepositoryDefinition;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ContextConfiguration;

/** Six ways a payment repository can reach checkout's table. */
@DataJdbcTest
@Import(RepositoryStatements.class)
@ContextConfiguration(classes = {TestPaymentApplication.class, ForeignTablesTest.TheseRepositories.class})
class ForeignTablesTest {

    // The repositories below, in place of payment's own. They lie outside example.shop,
    // so starting payment alone does not pick them up.
    @TestConfiguration
    @EnableJdbcRepositories(considerNestedRepositories = true,
            includeFilters = @Filter(type = FilterType.REGEX, pattern = ".*ForeignTablesTest.*"))
    static class TheseRepositories {
    }

    @Table("payment_charge")
    record Payment(@Id Long id, long orderId) {
    }

    @Table("checkout_order")
    record OrderView(@Id Long id, String customer) {
    }

    interface CustomerLookup extends Repository<Payment, Long> {

        @Query("SELECT customer FROM checkout_order WHERE id = :orderId")
        String customerOf(long orderId);
    }

    interface OrderViews extends Repository<OrderView, Long> {

        OrderView findById(long id);
    }

    interface ChargesWithCustomer extends Repository<Payment, Long> {

        @Query("""
                SELECT c.customer FROM payment_charge p
                JOIN checkout_order c ON c.id = p.order_id
                WHERE p.id = :chargeId""")
        String customerOfCharge(long chargeId);
    }

    interface ChargesOfCustomer extends Repository<Payment, Long> {

        @Query("""
                SELECT order_id FROM payment_charge
                WHERE order_id IN (SELECT id FROM checkout_order WHERE customer = :customer)""")
        List<Long> chargedOrdersOf(String customer);
    }

    // A repository declared by annotation instead of by extending Repository.
    @RepositoryDefinition(domainClass = Payment.class, idClass = Long.class)
    interface OrderCustomers {

        @Query("SELECT customer FROM checkout_order WHERE id = :orderId")
        String customerFor(long orderId);
    }

    /** A hand-written method with "?" parameters. */
    interface Renames {

        void rename(long orderId);
    }

    static class RenamesImpl implements Renames {

        private final JdbcClient client;

        RenamesImpl(JdbcClient client) {
            this.client = client;
        }

        @Override
        public void rename(long orderId) {
            client.sql("UPDATE checkout_order SET customer = 'paid' WHERE id = ?").param(orderId).update();
        }
    }

    interface CustomerChanges extends Repository<Payment, Long>, Renames {
    }

    @Autowired
    RepositoryStatements statements;

    @Autowired
    ApplicationContext context;

    @Test
    void theCheckNamesEveryMethodThatReachesTheForeignTable() {
        var missing = ": ERROR: relation \"checkout_order\" does not exist";
        assertThatThrownBy(() -> statements.check(context))
                .isInstanceOf(AssertionError.class)
                .hasMessage(String.join("\n",
                        "ChargesOfCustomer.chargedOrdersOf" + missing, // sub-query
                        "ChargesWithCustomer.customerOfCharge" + missing, // join
                        "CustomerChanges.rename" + missing, // hand-written update
                        "CustomerLookup.customerOf" + missing, // query
                        "OrderCustomers.customerFor" + missing, // repository declared by annotation
                        "OrderViews.findById" + missing)); // class mapped to the table
    }
}
