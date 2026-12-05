-- order_id refers to a checkout order by value only: no foreign key across slices.
CREATE TABLE payment_charge
(
    id        UUID PRIMARY KEY,
    order_id  UUID           NOT NULL,
    amount    NUMERIC(12, 2) NOT NULL
);
