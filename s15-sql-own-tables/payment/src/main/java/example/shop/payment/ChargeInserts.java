package example.shop.payment;

import java.util.List;

/** Hand-written repository methods. */
interface ChargeInserts {

    long insert(long orderId, long amountCents, Currency currency);

    long insertByPosition(long orderId, long amountCents, Currency currency);

    void changeAmount(long orderId, long amountCents);

    List<String> currenciesOf(long orderId);
}
