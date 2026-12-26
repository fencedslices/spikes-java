package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;

/** A JdbcTemplate call outside a repository is not recorded: it fails when a test runs it, because the table is not there. */
@DataJdbcTest
class ForeignJdbcTemplateTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void theCallFails() {
        assertThatThrownBy(() -> jdbc.queryForObject("SELECT customer FROM checkout_order WHERE id = ?", String.class, 1L))
                .isInstanceOf(BadSqlGrammarException.class)
                .hasMessage("PreparedStatementCallback; bad SQL grammar [SELECT customer FROM checkout_order WHERE id = ?]")
                .rootCause()
                .hasMessage("ERROR: relation \"checkout_order\" does not exist\n  Position: 22");
    }
}
