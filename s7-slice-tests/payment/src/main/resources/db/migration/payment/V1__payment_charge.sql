CREATE TABLE payment_charge
(
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id     BIGINT NOT NULL,
    amount_cents BIGINT NOT NULL
);
