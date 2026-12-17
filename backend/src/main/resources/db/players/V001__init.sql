CREATE TABLE players.players (
    id            uuid PRIMARY KEY,
    username      text        NOT NULL,
    password_hash text        NOT NULL,
    active        boolean     NOT NULL DEFAULT true,
    xp            bigint      NOT NULL DEFAULT 0 CHECK (xp >= 0),
    level         integer     NOT NULL DEFAULT 1 CHECK (level >= 1),
    token_version integer     NOT NULL DEFAULT 0,
    created_at    timestamptz NOT NULL,
    last_login_at timestamptz NOT NULL
);

-- Names are unique regardless of case: sign-in looks them up with lower().
CREATE UNIQUE INDEX players_username_key ON players.players (lower(username));
-- The admin list, newest sign-in first.
CREATE INDEX players_last_login ON players.players (last_login_at DESC, id);
