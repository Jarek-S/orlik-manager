--liquibase formatted sql

--changeset orlik:0020-match-selector
--comment: The player of the group who picks the teams of its match; nobody: the owner and admins do
ALTER TABLE match
    ADD COLUMN selector_player_id UUID,
    -- Only somebody without any match played is deleted for good; see also player_status_ck
    ADD CONSTRAINT match_selector_player_fk FOREIGN KEY (selector_player_id) REFERENCES player (id) ON DELETE SET NULL,
    ADD CONSTRAINT match_selector_player_mode_ck CHECK (selector_player_id IS NULL OR mode = 'GROUP');
CREATE INDEX match_selector_player_ix ON match (selector_player_id);
--rollback ALTER TABLE match DROP COLUMN selector_player_id;
