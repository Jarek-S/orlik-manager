--liquibase formatted sql

--changeset orlik:0021-drop-player-shirt-number
--comment: Nobody plays in numbered shirts; drops player_shirt_number_ck along with the column
ALTER TABLE player DROP COLUMN shirt_number;
--rollback ALTER TABLE player ADD COLUMN shirt_number INTEGER;
--rollback ALTER TABLE player ADD CONSTRAINT player_shirt_number_ck CHECK (shirt_number BETWEEN 1 AND 99);
