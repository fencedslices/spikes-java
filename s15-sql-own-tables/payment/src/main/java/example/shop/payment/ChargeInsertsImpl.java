package example.shop.payment;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;

class ChargeInsertsImpl implements ChargeInserts {

    private final NamedParameterJdbcTemplate jdbc;

    ChargeInsertsImpl(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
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
