-- The board slice's copy of the notes, kept from events. One row per note; the version orders updates.
CREATE TABLE note_copy
(
    id         UUID PRIMARY KEY,
    text       TEXT                     NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version    BIGINT                   NOT NULL
);
