--liquibase formatted sql

--changeset orlik:0004-quick-list
--comment: Quick list: links, its matches (one per date), organizer browsers and traces of expired lists
CREATE TABLE quick_list
(
    id                   UUID                     NOT NULL,
    public_token         VARCHAR(16)              NOT NULL,
    organizer_token_hash VARCHAR(64)              NOT NULL,
    repeats_weekly       BOOLEAN                  NOT NULL,
    empty_occurrences    INTEGER                  NOT NULL,
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at           TIMESTAMP WITH TIME ZONE NOT NULL,
    version              BIGINT                   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT quick_list_public_token_uk UNIQUE (public_token),
    CONSTRAINT quick_list_organizer_token_uk UNIQUE (organizer_token_hash)
);

CREATE TABLE quick_list_match
(
    quick_list_id UUID    NOT NULL,
    match_id      UUID    NOT NULL,
    sequence      INTEGER NOT NULL,
    PRIMARY KEY (quick_list_id, match_id),
    CONSTRAINT quick_list_match_list_fk FOREIGN KEY (quick_list_id) REFERENCES quick_list (id) ON DELETE CASCADE,
    CONSTRAINT quick_list_match_match_fk FOREIGN KEY (match_id) REFERENCES match (id),
    CONSTRAINT quick_list_match_match_uk UNIQUE (match_id),
    CONSTRAINT quick_list_match_sequence_uk UNIQUE (quick_list_id, sequence)
);

CREATE TABLE quick_list_device
(
    quick_list_id UUID                     NOT NULL,
    browser_hash  VARCHAR(64)              NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (quick_list_id, browser_hash),
    CONSTRAINT quick_list_device_list_fk FOREIGN KEY (quick_list_id) REFERENCES quick_list (id) ON DELETE CASCADE
);

-- Only the token and the date: the old link says "expired" and the token is never given out again
CREATE TABLE quick_list_expired
(
    public_token VARCHAR(16)              NOT NULL,
    expired_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (public_token)
);
--rollback DROP TABLE quick_list_expired; DROP TABLE quick_list_device; DROP TABLE quick_list_match; DROP TABLE quick_list;
