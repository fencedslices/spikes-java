-- The listener's effect: one row per event. The primary key makes a second effect for the same event impossible.
CREATE TABLE resubmission_effect
(
    event_id UUID PRIMARY KEY
);
