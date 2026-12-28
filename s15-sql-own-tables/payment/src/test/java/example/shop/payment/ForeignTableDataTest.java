package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.data.annotation.Id;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.data.repository.Repository;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Payment's data test database is built from payment's migrations, so checkout's table is not in it.
 * Each case reaches for that table in another way.
 */
@DataJdbcTest
class ForeignTableDataTest {

    @TestConfiguration
    @EnableJdbcRepositories(considerNestedRepositories = true)
    static class NestedRepositories {
    }

    @Table("checkout_order")
    record OrderView(@Id Long id, String customer) {
    }

    interface Charges extends Repository<Charge, Long> {

        @Query("SELECT customer FROM checkout_order WHERE id = :orderId")
        String customerOf(long orderId);

        @Query("""
                SELECT c.customer FROM payment_charge p
                JOIN checkout_order c ON c.id = p.order_id
                WHERE p.id = :chargeId""")
        String customerOfCharge(long chargeId);

        @Modifying
        @Query("UPDATE checkout_order SET customer = :customer WHERE id = :orderId")
        void rename(long orderId, String customer);
    }

    interface OrderViews extends Repository<OrderView, Long> {

        OrderView findById(long id);
    }

    @Autowired
    Charges charges;

    @Autowired
    OrderViews orderViews;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void aQueryOnTheForeignTableFails() {
        failsOnTheForeignTable(() -> charges.customerOf(1));
    }

    @Test
    void aClassMappedToTheForeignTableFails() {
        failsOnTheForeignTable(() -> orderViews.findById(1));
    }

    @Test
    void aJoinWithTheForeignTableFails() {
        failsOnTheForeignTable(() -> charges.customerOfCharge(1));
    }

    @Test
    void aJdbcTemplateCallOnTheForeignTableFails() {
        failsOnTheForeignTable(
                () -> jdbc.queryForList("SELECT customer FROM checkout_order", String.class));
    }

    @Test
    void aWriteToTheForeignTableFails() {
        failsOnTheForeignTable(() -> charges.rename(1, "x"));
    }

    private static void failsOnTheForeignTable(ThrowingCallable call) {
        assertThatThrownBy(call).rootCause()
                .hasMessageStartingWith("ERROR: relation \"checkout_order\" does not exist");
    }
}
