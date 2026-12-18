-- What a player has of each currency. No row means nothing yet.
CREATE TABLE economy.wallets (
    player_id uuid   NOT NULL,
    currency  text   NOT NULL,
    balance   bigint NOT NULL DEFAULT 0 CHECK (balance >= 0),
    PRIMARY KEY (player_id, currency)
);

-- Every change to a wallet, written in the same transaction as the change.
CREATE TABLE economy.ledger (
    id            bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    player_id     uuid        NOT NULL,
    currency      text        NOT NULL,
    delta         bigint      NOT NULL CHECK (delta <> 0),
    balance_after bigint      NOT NULL CHECK (balance_after >= 0),
    reason        text        NOT NULL,
    -- What caused the change, such as run:<id>; it counts only once per player.
    reference     text        NOT NULL,
    created_at    timestamptz NOT NULL DEFAULT now(),
    UNIQUE (player_id, reference)
);

-- A player's ledger, newest first.
CREATE INDEX ledger_player ON economy.ledger (player_id, id DESC);

-- The towers for sale; staff fill it.
CREATE TABLE economy.shop (
    tower    text    PRIMARY KEY,
    currency text    NOT NULL,
    price    bigint  NOT NULL CHECK (price >= 0),
    active   boolean NOT NULL
);

-- The towers each player bought.
CREATE TABLE economy.unlocks (
    player_id   uuid        NOT NULL,
    tower       text        NOT NULL,
    unlocked_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (player_id, tower)
);
