package example.shop.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import example.sharedschema.RepositoryStatements;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;

@DataJdbcTest
@Import(RepositoryStatements.class)
class CheckoutStatementsTest {

    @Autowired
    RepositoryStatements statements;

    @Autowired
    ApplicationContext context;

    @Test
    void everyStatementFitsCheckoutsTables() {
        var checked = statements.check(context);
        checked.forEach(statement -> System.out.println(statement.method() + ": " + statement.sql()));
        // The one-to-many aggregate: saving writes the order and its lines, deleting removes both.
        assertThat(checked).filteredOn(statement -> statement.method().equals("OrderRepository.save"))
                .extracting(RepositoryStatements.Statement::sql)
                .anyMatch(sql -> sql.startsWith("UPDATE \"checkout_order\""))
                .anyMatch(sql -> sql.startsWith("INSERT INTO \"checkout_order_line\""));
    }
}
