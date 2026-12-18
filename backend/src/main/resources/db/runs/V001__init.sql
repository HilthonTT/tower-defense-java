CREATE TABLE runs.runs (
    id            uuid        PRIMARY KEY,
    player_id     uuid        NOT NULL,
    map           text        NOT NULL,
    -- The rules the game was started with; its actions only replay under these.
    rules_version integer     NOT NULL,
    towers        text[]      NOT NULL,
    status        text        NOT NULL CHECK (status IN ('PLAYING', 'FINISHED', 'ABANDONED')),
    started_at    timestamptz NOT NULL,
    ended_at      timestamptz,
    -- The checked result; null unless the run is finished.
    won           boolean,
    score         bigint      CHECK (score >= 0),
    stars         integer     CHECK (stars BETWEEN 0 AND 3),
    waves_cleared integer     CHECK (waves_cleared >= 0),
    coins         integer     CHECK (coins >= 0),
    xp            integer     CHECK (xp >= 0),
    ticks         integer     CHECK (ticks >= 0),
    actions       jsonb,
    CHECK ((status = 'PLAYING') = (ended_at IS NULL)),
    CHECK (status <> 'FINISHED' OR num_nulls(won, score, stars, waves_cleared, coins, xp, ticks, actions) = 0)
);

-- A player has at most one open game.
CREATE UNIQUE INDEX runs_open ON runs.runs (player_id) WHERE status = 'PLAYING';
-- The player's history, newest first, and the best results.
CREATE INDEX runs_history ON runs.runs (player_id, started_at DESC, id) WHERE status = 'FINISHED';
-- Closing games that were never finished.
CREATE INDEX runs_stale ON runs.runs (started_at) WHERE status = 'PLAYING';
