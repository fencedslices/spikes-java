package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.ModuleSlicing;
import org.springframework.modulith.test.ModuleTestExecution;

/** Questions 2, 4 and 5: payment's repository test sees payment's table and nothing else. */
@DataJdbcTest
@ModuleSlicing
@Import(TestDatabase.class)
class ChargeRepositoryTest {

    @Autowired
    ChargeRepository charges;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ApplicationContext context;

    @Test
    void onlyPaymentsSchemaAndRepository() {
        System.out.println("S7 payment @ModuleSlicing: " + TestDatabase.tables(jdbc));
        assertThat(TestDatabase.tables(jdbc)).containsExactly("flyway_schema_history_payment", "payment_charge");
        assertThat(TestDatabase.history(jdbc, "flyway_schema_history_payment")).containsExactly("1 payment charge");
        assertThat(context.getBeanNamesForType(ModuleTestExecution.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(PaymentListener.class)).isEmpty();

        charges.save(new Charge(null, 7, 4250));
        assertThat(charges.findByOrderId(7)).hasValueSatisfying(c -> assertThat(c.amountCents()).isEqualTo(4250));
    }

    @Test
    void checkoutsTableIsMissing() {
        assertThatThrownBy(() -> jdbc.queryForList("SELECT id FROM checkout_order"))
                .isInstanceOf(BadSqlGrammarException.class)
                .rootCause().hasMessageContaining("relation \"checkout_order\" does not exist");
    }
}
