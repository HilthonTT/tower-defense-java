-- The event tables that every module schema has; see EventBus.
-- ${schema} is replaced with the module's schema.

-- Events this module published, written in the same transaction as the change.
CREATE TABLE IF NOT EXISTS ${schema}.outbox (
    id           uuid        PRIMARY KEY,
    type         text        NOT NULL,
    payload      jsonb       NOT NULL,
    occurred_at  timestamptz NOT NULL,
    -- Claims so far; an event with the maximum is parked until someone retries it.
    attempts     integer     NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    -- When a worker may claim it next: after a retry delay, or when a lease ends.
    available_at timestamptz NOT NULL DEFAULT now(),
    -- Null until the transport took it.
    processed_at timestamptz,
    last_error   text
);

-- Workers claim due, undelivered events in this order.
CREATE INDEX IF NOT EXISTS outbox_due ON ${schema}.outbox (available_at, id) WHERE processed_at IS NULL;
-- Purging delivered events.
CREATE INDEX IF NOT EXISTS outbox_processed ON ${schema}.outbox (processed_at) WHERE processed_at IS NOT NULL;

-- Events each subscription of this module handled, so a repeated delivery does nothing.
CREATE TABLE IF NOT EXISTS ${schema}.inbox (
    event_id     uuid        NOT NULL,
    subscription text        NOT NULL,
    processed_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (event_id, subscription)
);

-- Purging old inbox rows.
CREATE INDEX IF NOT EXISTS inbox_processed ON ${schema}.inbox (processed_at);
