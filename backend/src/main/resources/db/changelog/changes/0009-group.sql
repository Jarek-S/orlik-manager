--liquibase formatted sql

--changeset orlik:0009-group
--comment: Groups and the players' profiles in them — for now what creating a group needs (settings and personal data come later)
CREATE TABLE player_group
(
    id         UUID                     NOT NULL,
    name       VARCHAR(60)              NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by UUID                     NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_by UUID                     NOT NULL,
    version    BIGINT                   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT player_group_created_by_fk FOREIGN KEY (created_by) REFERENCES account (id),
    CONSTRAINT player_group_updated_by_fk FOREIGN KEY (updated_by) REFERENCES account (id)
);

CREATE TABLE player
(
    id           UUID                     NOT NULL,
    group_id     UUID                     NOT NULL,
    account_id   UUID,
    display_name VARCHAR(40)              NOT NULL,
    role         VARCHAR(20)              NOT NULL,
    joined_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by   UUID                     NOT NULL,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_by   UUID                     NOT NULL,
    version      BIGINT                   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT player_group_fk FOREIGN KEY (group_id) REFERENCES player_group (id),
    CONSTRAINT player_account_fk FOREIGN KEY (account_id) REFERENCES account (id),
    CONSTRAINT player_created_by_fk FOREIGN KEY (created_by) REFERENCES account (id),
    CONSTRAINT player_updated_by_fk FOREIGN KEY (updated_by) REFERENCES account (id),
    CONSTRAINT player_group_account_uk UNIQUE (group_id, account_id),
    CONSTRAINT player_role_ck CHECK (role IN ('OWNER', 'ADMIN', 'PLAYER')),
    -- A managed player (no account) cannot run the group
    CONSTRAINT player_managed_role_ck CHECK (account_id IS NOT NULL OR role = 'PLAYER')
);

CREATE UNIQUE INDEX player_one_owner_uk ON player (group_id) WHERE role = 'OWNER';
CREATE INDEX player_account_ix ON player (account_id);
--rollback DROP TABLE player; DROP TABLE player_group;
