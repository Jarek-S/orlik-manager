--liquibase formatted sql

--changeset orlik:0015-player-details
--comment: Optional birth year, height and weight of a player; the whole group sees them only if the person chose so
ALTER TABLE player ADD COLUMN birth_year INTEGER;
ALTER TABLE player ADD COLUMN height_cm INTEGER;
ALTER TABLE player ADD COLUMN weight_kg INTEGER;
ALTER TABLE player ADD COLUMN details_shared BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE player ALTER COLUMN details_shared DROP DEFAULT;
ALTER TABLE player ADD CONSTRAINT player_birth_year_ck CHECK (birth_year BETWEEN 1900 AND 2100);
ALTER TABLE player ADD CONSTRAINT player_height_cm_ck CHECK (height_cm BETWEEN 100 AND 250);
ALTER TABLE player ADD CONSTRAINT player_weight_kg_ck CHECK (weight_kg BETWEEN 20 AND 250);
-- Only the person decides to show them, so nobody's profile without an account does
ALTER TABLE player ADD CONSTRAINT player_details_shared_ck CHECK (NOT details_shared OR account_id IS NOT NULL);
--rollback ALTER TABLE player DROP COLUMN details_shared; ALTER TABLE player DROP COLUMN weight_kg; ALTER TABLE player DROP COLUMN height_cm; ALTER TABLE player DROP COLUMN birth_year;
