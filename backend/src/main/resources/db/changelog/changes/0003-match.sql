--liquibase formatted sql

--changeset orlik:0003-match
--comment: Matches and sign-ups — for now only the columns the quick list needs (more come with groups)
CREATE TABLE match
(
    id             UUID                     NOT NULL,
    mode           VARCHAR(20)              NOT NULL,
    status         VARCHAR(20)              NOT NULL,
    match_date     DATE                     NOT NULL,
    starts_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    venue_text     VARCHAR(120)             NOT NULL,
    signup_limit   INTEGER                  NOT NULL,
    note           VARCHAR(500),
    signups_closed BOOLEAN                  NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    version        BIGINT                   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT match_mode_ck CHECK (mode IN ('QUICK_LIST')),
    CONSTRAINT match_status_ck CHECK (status IN ('SCHEDULED', 'PLAYED')),
    CONSTRAINT match_signup_limit_ck CHECK (signup_limit BETWEEN 2 AND 50)
);

CREATE TABLE signup
(
    id                 UUID                     NOT NULL,
    match_id           UUID                     NOT NULL,
    guest_name         VARCHAR(40)              NOT NULL,
    status             VARCHAR(20)              NOT NULL,
    signed_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    withdrawn_at       TIMESTAMP WITH TIME ZONE,
    browser_hash       VARCHAR(64),
    added_by_organizer BOOLEAN                  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT signup_match_fk FOREIGN KEY (match_id) REFERENCES match (id) ON DELETE CASCADE,
    CONSTRAINT signup_status_ck CHECK (status IN ('CONFIRMED', 'WAITLIST', 'WITHDRAWN')),
    CONSTRAINT signup_withdrawn_ck CHECK ((status = 'WITHDRAWN') = (withdrawn_at IS NOT NULL))
);

CREATE INDEX signup_match_ix ON signup (match_id, signed_at);
--rollback DROP TABLE signup; DROP TABLE match;
