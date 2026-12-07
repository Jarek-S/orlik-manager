--liquibase formatted sql

--changeset orlik:0006-lineups
--comment: Two teams of a match and who plays in which — for now only what the quick list needs (more in phase 5)
ALTER TABLE match
    ADD COLUMN lineups_published BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE match
    ALTER COLUMN lineups_published DROP DEFAULT;

CREATE TABLE match_team
(
    id       UUID        NOT NULL,
    match_id UUID        NOT NULL,
    side     VARCHAR(10) NOT NULL,
    name     VARCHAR(30),
    PRIMARY KEY (id),
    CONSTRAINT match_team_match_fk FOREIGN KEY (match_id) REFERENCES match (id) ON DELETE CASCADE,
    CONSTRAINT match_team_side_uk UNIQUE (match_id, side),
    CONSTRAINT match_team_side_ck CHECK (side IN ('HOME', 'AWAY'))
);

-- Every match has both teams from the start: also the ones created before this change
INSERT INTO match_team (id, match_id, side)
SELECT uuidv7(), id, side
FROM match
         CROSS JOIN (VALUES ('HOME'), ('AWAY')) AS sides (side);

CREATE TABLE lineup_entry
(
    id            UUID NOT NULL,
    match_id      UUID NOT NULL,
    match_team_id UUID NOT NULL,
    signup_id     UUID NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT lineup_entry_match_fk FOREIGN KEY (match_id) REFERENCES match (id) ON DELETE CASCADE,
    CONSTRAINT lineup_entry_team_fk FOREIGN KEY (match_team_id) REFERENCES match_team (id) ON DELETE CASCADE,
    CONSTRAINT lineup_entry_signup_fk FOREIGN KEY (signup_id) REFERENCES signup (id) ON DELETE CASCADE,
    -- One person plays in at most one team
    CONSTRAINT lineup_entry_signup_uk UNIQUE (signup_id)
);

CREATE INDEX lineup_entry_match_ix ON lineup_entry (match_id);
CREATE INDEX lineup_entry_team_ix ON lineup_entry (match_team_id);
--rollback DROP TABLE lineup_entry; DROP TABLE match_team; ALTER TABLE match DROP COLUMN lineups_published;
