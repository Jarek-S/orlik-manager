--liquibase formatted sql

--changeset orlik:0013-group-closed
--comment: A closed group: its members still see it, nothing in it changes until the owner opens it again
ALTER TABLE player_group ADD COLUMN closed_at TIMESTAMP WITH TIME ZONE;
--rollback ALTER TABLE player_group DROP COLUMN closed_at;
