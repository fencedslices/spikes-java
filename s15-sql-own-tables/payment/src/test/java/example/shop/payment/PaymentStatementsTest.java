package example.shop.payment;

import static org.assertj.core.api.Assertions.assertThat;

import example.sharedschema.RepositoryStatements;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;

@DataJdbcTest
@Import(RepositoryStatements.class)
class PaymentStatementsTest {

    @Autowired
    RepositoryStatements statements;

    @Autowired
    ApplicationContext context;

    @Test
    void everyStatementFitsPaymentsTables() {
        var checked = statements.check(context);
        checked.forEach(statement -> System.out.println(statement.method() + ": " + statement.sql()));
        assertThat(checked).extracting(RepositoryStatements.Statement::method).contains(
                "ChargeRepository.save", "ChargeRepository.findById", "ChargeRepository.deleteById",
                "ChargeRepository.findByOrderIdAndAmountCurrency", "ChargeRepository.ordersChargedAtLeast",
                "ChargeRepository.chargeOnce",
                // Methods that return a primitive long or boolean.
                "ChargeRepository.countByOrderId", "ChargeRepository.existsByOrderId",
                "ChargeRepository.chargesIn", "ChargeRepository.isUsed",
                // Pages, slices, an insert that reads its generated key, and enum, UUID, Instant and Sort parameters.
                "ChargeRepository.findByAmountCurrency", "ChargeRepository.findByAmountAmountCents",
                "ChargeRepository.insert", "ChargeRepository.findByReferenceAndChargedAtBefore",
                // "?" parameters through JdbcClient, and a list built from one value.
                "ChargeRepository.insertByPosition", "ChargeRepository.changeAmount", "ChargeRepository.currenciesOf");
        // A page is asked for beyond the first, so its count statement is made too.
        assertThat(checked).filteredOn(statement -> statement.method().equals("ChargeRepository.findByAmountCurrency"))
                .extracting(RepositoryStatements.Statement::sql)
                .anyMatch(sql -> sql.startsWith("SELECT COUNT("));
        // The embedded value is written to columns of the charge's own table.
        assertThat(checked).extracting(RepositoryStatements.Statement::sql)
                .anyMatch(sql -> sql.startsWith("UPDATE \"payment_charge\"") && sql.contains("\"currency\" = :currency"));
    }
}
