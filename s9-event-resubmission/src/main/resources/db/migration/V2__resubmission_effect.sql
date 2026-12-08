-- The listener's effect: one row per event, so a second effect for the same event fails.
CREATE TABLE resubmission_effect
(
    event_id UUID PRIMARY KEY
);
