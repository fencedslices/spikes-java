-- The notes slice's own table: the list reads it directly.
CREATE TABLE note
(
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    text       TEXT                     NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    saved_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    version    BIGINT                   NOT NULL
);
