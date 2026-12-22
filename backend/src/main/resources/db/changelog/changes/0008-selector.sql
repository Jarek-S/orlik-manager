--liquibase formatted sql

--changeset orlik:0008-selector
--comment: The person who picks the teams of a quick list date, and the browsers allowed to do it for them
ALTER TABLE match
    ADD COLUMN selector_signup_id UUID,
    ADD COLUMN selector_token_hash VARCHAR(64),
    ADD COLUMN selector_browser_hash VARCHAR(64),
    ADD CONSTRAINT match_selector_signup_fk FOREIGN KEY (selector_signup_id) REFERENCES signup (id) ON DELETE SET NULL,
    ADD CONSTRAINT match_selector_token_uk UNIQUE (selector_token_hash);
--rollback ALTER TABLE match DROP COLUMN selector_browser_hash, DROP COLUMN selector_token_hash, DROP COLUMN selector_signup_id;
