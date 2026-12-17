-- The trace an event was published in, so its subscribers join the same trace.
ALTER TABLE ${schema}.outbox ADD COLUMN IF NOT EXISTS trace_parent text;

-- Deliveries one subscription of this module could not handle, kept until someone retries them.
CREATE TABLE IF NOT EXISTS ${schema}.dead_letters (
    event_id     uuid        NOT NULL,
    subscription text        NOT NULL,
    type         text        NOT NULL,
    payload      jsonb       NOT NULL,
    occurred_at  timestamptz NOT NULL,
    attempts     integer     NOT NULL CHECK (attempts > 0),
    error        text,
    failed_at    timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (event_id, subscription)
);

-- The admin list, oldest event first.
CREATE INDEX IF NOT EXISTS dead_letters_occurred ON ${schema}.dead_letters (occurred_at);
