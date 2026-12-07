--liquibase formatted sql

--changeset orlik:0007-signup-limit-check
--comment: The database checks only that the number of places makes sense; the minimum (8) is a rule of the API
ALTER TABLE match
    DROP CONSTRAINT match_signup_limit_ck;
ALTER TABLE match
    ADD CONSTRAINT match_signup_limit_ck CHECK (signup_limit > 0 AND signup_limit <= 50);
--rollback ALTER TABLE match DROP CONSTRAINT match_signup_limit_ck;
--rollback ALTER TABLE match ADD CONSTRAINT match_signup_limit_ck CHECK (signup_limit BETWEEN 2 AND 50);
