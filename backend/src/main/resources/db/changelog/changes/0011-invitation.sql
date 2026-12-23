--liquibase formatted sql

--changeset orlik:0011-invitation
--comment: Personal invitations: a link with which one person takes over the profile of a player without an account
CREATE TABLE invitation
(
    id          UUID                     NOT NULL,
    -- A removed player takes their invitations along
    player_id   UUID                     NOT NULL,
    -- SHA-256 of the token in the link; the token itself is shown once and never kept
    token_hash  VARCHAR(64)              NOT NULL,
    status      VARCHAR(20)              NOT NULL,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by  UUID                     NOT NULL,
    accepted_at TIMESTAMP WITH TIME ZONE,
    accepted_by UUID,
    PRIMARY KEY (id),
    CONSTRAINT invitation_player_fk FOREIGN KEY (player_id) REFERENCES player (id) ON DELETE CASCADE,
    CONSTRAINT invitation_created_by_fk FOREIGN KEY (created_by) REFERENCES account (id),
    CONSTRAINT invitation_accepted_by_fk FOREIGN KEY (accepted_by) REFERENCES account (id),
    CONSTRAINT invitation_token_uk UNIQUE (token_hash),
    CONSTRAINT invitation_status_ck CHECK (status IN ('PENDING', 'ACCEPTED', 'REVOKED')),
    CONSTRAINT invitation_accepted_ck CHECK
        ((status = 'ACCEPTED') = (accepted_at IS NOT NULL) AND (accepted_at IS NULL) = (accepted_by IS NULL))
);

-- One link per player at a time: a new one replaces the old one
CREATE UNIQUE INDEX invitation_one_pending_uk ON invitation (player_id) WHERE status = 'PENDING';
CREATE INDEX invitation_player_ix ON invitation (player_id);
--rollback DROP TABLE invitation;
