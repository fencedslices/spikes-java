CREATE TABLE payment_received
(
  order_id    UUID PRIMARY KEY,
  total_cents INT  NOT NULL,
  currency    TEXT NOT NULL
);
