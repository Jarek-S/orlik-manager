--liquibase formatted sql

--changeset orlik:0017-group-match
--comment: Matches of a group (among its own players) next to the quick list ones; a pitch leaves the list but not the matches
ALTER TABLE pitch
    ADD COLUMN removed_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE match
    -- A group deleted for good takes its matches along
    ADD COLUMN group_id UUID,
    ADD COLUMN pitch_id UUID,
    ADD COLUMN players_per_team INTEGER,
    ADD COLUMN with_goalkeeper BOOLEAN,
    ADD COLUMN signup_deadline TIMESTAMP WITH TIME ZONE,
    ADD COLUMN created_by UUID,
    ADD COLUMN updated_by UUID,
    ALTER COLUMN venue_text DROP NOT NULL,
    DROP CONSTRAINT match_mode_ck;
ALTER TABLE match
    ADD CONSTRAINT match_mode_ck CHECK (mode IN ('QUICK_LIST', 'GROUP')),
    ADD CONSTRAINT match_group_fk FOREIGN KEY (group_id) REFERENCES player_group (id) ON DELETE CASCADE,
    ADD CONSTRAINT match_pitch_fk FOREIGN KEY (pitch_id) REFERENCES pitch (id),
    ADD CONSTRAINT match_created_by_fk FOREIGN KEY (created_by) REFERENCES account (id),
    ADD CONSTRAINT match_updated_by_fk FOREIGN KEY (updated_by) REFERENCES account (id),
    ADD CONSTRAINT match_place_ck CHECK (num_nonnulls(pitch_id, venue_text) = 1),
    ADD CONSTRAINT match_players_per_team_ck CHECK (players_per_team BETWEEN 4 AND 11),
    ADD CONSTRAINT match_signup_deadline_ck CHECK (signup_deadline <= starts_at),
    ADD CONSTRAINT match_group_ck CHECK (num_nonnulls(group_id, players_per_team, with_goalkeeper, signup_deadline,
                                                      created_by, updated_by)
                                         = CASE mode WHEN 'GROUP' THEN 6 ELSE 0 END),
    ADD CONSTRAINT match_quick_list_place_ck CHECK (mode = 'GROUP' OR pitch_id IS NULL);

CREATE INDEX match_group_ix ON match (group_id, starts_at);
CREATE INDEX match_pitch_ix ON match (pitch_id);
--rollback DELETE FROM match WHERE mode = 'GROUP';
--rollback ALTER TABLE match DROP CONSTRAINT match_quick_list_place_ck, DROP CONSTRAINT match_group_ck, DROP CONSTRAINT match_place_ck, DROP CONSTRAINT match_mode_ck, DROP COLUMN group_id, DROP COLUMN pitch_id, DROP COLUMN players_per_team, DROP COLUMN with_goalkeeper, DROP COLUMN signup_deadline, DROP COLUMN created_by, DROP COLUMN updated_by, ALTER COLUMN venue_text SET NOT NULL;
--rollback ALTER TABLE match ADD CONSTRAINT match_mode_ck CHECK (mode IN ('QUICK_LIST'));
--rollback ALTER TABLE pitch DROP COLUMN removed_at;
