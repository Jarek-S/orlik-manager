--liquibase formatted sql

--changeset orlik:0023-match-goals
--comment: What happened in a match of a group, for now only goals; independent of the result typed in (match.score_*)
CREATE TABLE match_event
(
    id               UUID        NOT NULL,
    match_id         UUID        NOT NULL,
    -- The order in the match; gaps stay after events taken back
    seq              INTEGER     NOT NULL,
    type             VARCHAR(20) NOT NULL,
    -- The team the goal counts for, also an own goal
    side             VARCHAR(4)  NOT NULL,
    player_id        UUID        NOT NULL,
    assist_player_id UUID,
    own_goal         BOOLEAN     NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    created_by       UUID        NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT match_event_match_fk FOREIGN KEY (match_id) REFERENCES match (id) ON DELETE CASCADE,
    -- A player who has played is never deleted alone, only with the whole group (see 0018-player-signup)
    CONSTRAINT match_event_player_fk FOREIGN KEY (player_id) REFERENCES player (id) ON DELETE CASCADE,
    CONSTRAINT match_event_assist_fk FOREIGN KEY (assist_player_id) REFERENCES player (id) ON DELETE CASCADE,
    CONSTRAINT match_event_created_by_fk FOREIGN KEY (created_by) REFERENCES account (id),
    CONSTRAINT match_event_seq_uk UNIQUE (match_id, seq),
    CONSTRAINT match_event_type_ck CHECK (type IN ('GOAL')),
    CONSTRAINT match_event_side_ck CHECK (side IN ('HOME', 'AWAY')),
    CONSTRAINT match_event_assist_ck CHECK (assist_player_id IS NULL
        OR (assist_player_id <> player_id AND NOT own_goal))
);

CREATE INDEX match_event_player_ix ON match_event (player_id);
CREATE INDEX match_event_assist_ix ON match_event (assist_player_id);
--rollback DROP TABLE match_event;
