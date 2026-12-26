package example.shop.payment;

import java.util.List;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;

interface ChargeRepository extends CrudRepository<Charge, Long> {

    List<Charge> findByOrderIdAndAmountCurrency(long orderId, String currency);

    long countByOrderId(long orderId);

    boolean existsByOrderId(long orderId);

    @Query("SELECT count(*) FROM payment_charge WHERE currency = :currency")
    long chargesIn(String currency);

    @Query("SELECT EXISTS (SELECT 1 FROM payment_charge WHERE currency = :currency)")
    boolean isUsed(String currency);

    @Query("""
            WITH totals AS (
                SELECT order_id, sum(amount_cents) AS total FROM payment_charge GROUP BY order_id)
            SELECT order_id FROM totals WHERE total >= :atLeast ORDER BY order_id""")
    List<Long> ordersChargedAtLeast(long atLeast);

    @Modifying
    @Query("""
            INSERT INTO payment_charge (order_id, amount_cents, currency)
            VALUES (:orderId, :amountCents, :currency)
            ON CONFLICT (order_id) DO NOTHING""")
    int chargeOnce(long orderId, long amountCents, String currency);
}
