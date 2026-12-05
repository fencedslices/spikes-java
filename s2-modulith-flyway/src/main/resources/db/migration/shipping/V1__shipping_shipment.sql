-- order_id refers to a checkout order by value only: no foreign key across slices.
CREATE TABLE shipping_shipment
(
    id        UUID PRIMARY KEY,
    order_id  UUID NOT NULL,
    shipped   BOOLEAN NOT NULL DEFAULT FALSE
);
