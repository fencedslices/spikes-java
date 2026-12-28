package example.shop.payment;

/** A hand-written repository method. */
interface ChargeInserts {

    long insert(long orderId, long amountCents, Currency currency);
}
