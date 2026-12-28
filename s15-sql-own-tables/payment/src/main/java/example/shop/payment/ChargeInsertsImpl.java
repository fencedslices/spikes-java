package example.shop.payment;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;

class ChargeInsertsImpl implements ChargeInserts {

    private final NamedParameterJdbcTemplate jdbc;

    private final JdbcClient client;

    ChargeInsertsImpl(NamedParameterJdbcTemplate jdbc, JdbcClient client) {
        this.jdbc = jdbc;
        this.client = client;
    }

    // With "?" parameters, JdbcClient hands a statement creator to the JdbcTemplate, not SQL text.
    @Override
    public long insertByPosition(long orderId, long amountCents, Currency currency) {
        var keys = new GeneratedKeyHolder();
        client.sql("INSERT INTO payment_charge (order_id, amount_cents, currency) VALUES (?, ?, ?)")
                .params(orderId, amountCents, currency.name())
                .update(keys, "id");
        return keys.getKey().longValue();
    }

    @Override
    public void changeAmount(long orderId, long amountCents) {
        client.sql("UPDATE payment_charge SET amount_cents = ? WHERE order_id = ?")
                .params(amountCents, orderId)
                .update();
    }

    @Override
    public List<String> currenciesOf(long orderId) {
        var joined = jdbc.queryForObject("SELECT string_agg(currency, ',') FROM payment_charge WHERE order_id = :orderId",
                Map.of("orderId", orderId), String.class);
        return joined == null ? List.of() : List.of(joined.split(","));
    }

    @Override
    public long insert(long orderId, long amountCents, Currency currency) {
        var keys = new GeneratedKeyHolder();
        jdbc.update("""
                INSERT INTO payment_charge (order_id, amount_cents, currency)
                VALUES (:orderId, :amountCents, :currency)""",
                new MapSqlParameterSource(Map.of("orderId", orderId, "amountCents", amountCents,
                        "currency", currency.name())),
                keys, new String[] { "id" });
        return keys.getKey().longValue();
    }
}
