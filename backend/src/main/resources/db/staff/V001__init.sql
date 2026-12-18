CREATE TABLE staff.accounts (
    id            uuid        PRIMARY KEY,
    -- Always lower case, so it is unique regardless of case.
    email         text        NOT NULL UNIQUE CHECK (email = lower(email)),
    name          text        NOT NULL,
    role          text        NOT NULL,
    active        boolean     NOT NULL DEFAULT true,
    -- Null when the person signs in through an identity provider.
    password_hash text,
    -- The person's id at the identity provider; null until the first sign-in there.
    oidc_subject  text        UNIQUE,
    token_version integer     NOT NULL DEFAULT 0,
    created_at    timestamptz NOT NULL
);
