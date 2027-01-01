--liquibase formatted sql

--changeset orlik:0018-player-signup
--comment: Players of a group sign up for its matches; a queue admins can reorder; a removed person's name is forgotten
ALTER TABLE signup
    ALTER COLUMN guest_name DROP NOT NULL,
    -- A player deleted for good never played (see player_status_ck below), so no history goes with them
    ADD COLUMN player_id UUID,
    ADD COLUMN added_by  UUID,
    ADD COLUMN queue_no  INTEGER;
UPDATE signup
SET queue_no = numbered.no
FROM (SELECT id, row_number() OVER (PARTITION BY match_id ORDER BY signed_at, id) AS no FROM signup) AS numbered
WHERE numbered.id = signup.id;
ALTER TABLE signup
    ALTER COLUMN queue_no SET NOT NULL,
    ADD CONSTRAINT signup_player_fk FOREIGN KEY (player_id) REFERENCES player (id) ON DELETE CASCADE,
    ADD CONSTRAINT signup_added_by_fk FOREIGN KEY (added_by) REFERENCES account (id),
    ADD CONSTRAINT signup_who_ck CHECK (num_nonnulls(player_id, guest_name) = 1),
    ADD CONSTRAINT signup_added_by_ck CHECK ((player_id IS NULL) = (added_by IS NULL)),
    ADD CONSTRAINT signup_player_uk UNIQUE (match_id, player_id);
CREATE INDEX signup_player_ix ON signup (player_id);

-- REMOVED: deleted, but has played; only an empty profile stays for the matches
ALTER TABLE player
    ALTER COLUMN display_name DROP NOT NULL,
    DROP CONSTRAINT player_status_ck;
ALTER TABLE player
    ADD CONSTRAINT player_status_ck CHECK (status IN ('ACTIVE', 'LEFT', 'REMOVED')),
    ADD CONSTRAINT player_name_ck CHECK ((status = 'REMOVED') = (display_name IS NULL));
--rollback DELETE FROM signup WHERE player_id IS NOT NULL;
--rollback DELETE FROM player WHERE status = 'REMOVED';
--rollback ALTER TABLE player DROP CONSTRAINT player_name_ck, DROP CONSTRAINT player_status_ck, ALTER COLUMN display_name SET NOT NULL;
--rollback ALTER TABLE player ADD CONSTRAINT player_status_ck CHECK (status IN ('ACTIVE', 'LEFT'));
--rollback ALTER TABLE signup DROP COLUMN player_id, DROP COLUMN added_by, DROP COLUMN queue_no, ALTER COLUMN guest_name SET NOT NULL;
