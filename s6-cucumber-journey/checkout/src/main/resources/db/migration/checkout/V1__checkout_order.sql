CREATE TABLE checkout_order
(
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    total_cents BIGINT NOT NULL
);
