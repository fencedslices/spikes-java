package example.foreign.payment;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Objects;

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
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.data.annotation.Id;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.data.repository.Repository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ContextConfiguration;

/** The check fails, and does not pass, when it could not look at a method. */
@DataJdbcTest
@Import(RepositoryStatements.class)
@ContextConfiguration(classes = {TestPaymentApplication.class, UncheckedMethodsTest.TheseRepositories.class})
class UncheckedMethodsTest {

    @TestConfiguration
    @EnableJdbcRepositories(considerNestedRepositories = true,
            includeFilters = @Filter(type = FilterType.REGEX, pattern = ".*UncheckedMethodsTest.*"))
    static class TheseRepositories {
    }

    @Table("payment_charge")
    record Payment(@Id Long id, long orderId) {
    }

    /** Hand-written repository methods. */
    interface Reports {

        List<String> currencies();

        String title();

        void copyLatest();
    }

    static class ReportsImpl implements Reports {

        private final JdbcTemplate plain;
        private final NamedParameterJdbcTemplate named;

        ReportsImpl(JdbcTemplate plain, NamedParameterJdbcTemplate named) {
            this.plain = plain;
            this.named = named;
        }

        // Recorded through the plain JdbcTemplate bean too, so the check does not name this method.
        @Override
        public List<String> currencies() {
            return plain.queryForList("SELECT currency FROM payment_charge", String.class);
        }

        @Override
        public String title() {
            return "Charges"; // no SQL at all
        }

        // The stand-in returns no value, so the second statement is never made.
        @Override
        public void copyLatest() {
            var latest = named.queryForObject("SELECT max(order_id) FROM payment_charge", Map.of(), Long.class);
            Objects.requireNonNull(latest, "no charge");
            named.update("INSERT INTO checkout_order (customer) VALUES (:latest)", Map.of("latest", latest));
        }
    }

    interface PaymentReports extends Repository<Payment, Long>, Reports {
    }

    @Autowired
    RepositoryStatements statements;

    @Autowired
    ApplicationContext context;

    @Test
    void namesAMethodWithoutStatementsAndAMethodThatThrows() {
        assertThatThrownBy(() -> statements.check(context))
                .isInstanceOf(AssertionError.class)
                .hasMessage("""
                        PaymentReports.copyLatest: could not record its statements: java.lang.NullPointerException: no charge
                        PaymentReports.title: no statement recorded""");
    }

    @Test
    void failsWhenThereIsNoRepository() {
        assertThatThrownBy(() -> statements.check(new StaticApplicationContext()))
                .isInstanceOf(AssertionError.class)
                .hasMessage("no Spring Data repository in this context, so nothing was checked");
    }
}
