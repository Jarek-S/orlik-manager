--liquibase formatted sql

--changeset orlik:0010-player-shirt-number
--comment: A player's usual shirt number in the group; not unique on purpose (a repeated one is only a warning)
ALTER TABLE player ADD COLUMN shirt_number INTEGER;
ALTER TABLE player ADD CONSTRAINT player_shirt_number_ck CHECK (shirt_number BETWEEN 1 AND 99);
--rollback ALTER TABLE player DROP COLUMN shirt_number;
