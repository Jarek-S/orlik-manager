--liquibase formatted sql

--changeset orlik:0012-player-status
--comment: Players who left the group or were removed from it: the profile stays (without the account), so it can come back
ALTER TABLE player ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE player ALTER COLUMN status DROP DEFAULT;
ALTER TABLE player ADD COLUMN left_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE player ADD CONSTRAINT player_status_ck CHECK (status IN ('ACTIVE', 'LEFT'));
ALTER TABLE player ADD CONSTRAINT player_left_at_ck CHECK ((status = 'LEFT') = (left_at IS NOT NULL));
-- Whoever left has no access: the account is detached, a return takes a new invitation
ALTER TABLE player ADD CONSTRAINT player_left_account_ck CHECK (status = 'ACTIVE' OR account_id IS NULL);
--rollback ALTER TABLE player DROP COLUMN left_at; ALTER TABLE player DROP COLUMN status;
