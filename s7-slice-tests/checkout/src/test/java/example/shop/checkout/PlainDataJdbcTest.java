package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Question 2(b): without @ModuleSlicing, Modulith's Flyway strategy still runs. */
@DataJdbcTest
@Import(TestDatabase.class)
class PlainDataJdbcTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void flywayRanOnlyCheckoutIntoItsOwnHistory() {
        assertThat(TestDatabase.tables(jdbc)).containsExactly("checkout_order", "flyway_schema_history_checkout");
        assertThat(TestDatabase.history(jdbc, "flyway_schema_history_checkout")).containsExactly("1 checkout order");
    }
}
