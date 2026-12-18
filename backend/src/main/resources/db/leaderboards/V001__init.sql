-- Each player's best result per map and period.
CREATE TABLE leaderboards.entries (
    map         text        NOT NULL,
    -- all-time, or an ISO week in UTC such as 2026-W51.
    period      text        NOT NULL,
    player_id   uuid        NOT NULL,
    best_score  bigint      NOT NULL CHECK (best_score > 0),
    wins        integer     NOT NULL CHECK (wins >= 0),
    games       integer     NOT NULL CHECK (games >= wins),
    -- When the best score was first reached; it decides ties.
    achieved_at timestamptz NOT NULL,
    PRIMARY KEY (map, period, player_id)
);

-- A board in order, and counting who is ahead of a player.
CREATE INDEX entries_ranking ON leaderboards.entries (map, period, best_score DESC, achieved_at, player_id);

-- Copied from the players module, which announces every new player.
CREATE TABLE leaderboards.player_names (
    player_id uuid PRIMARY KEY,
    username  text NOT NULL
);
