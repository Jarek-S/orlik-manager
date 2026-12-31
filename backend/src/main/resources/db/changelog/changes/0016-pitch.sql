--liquibase formatted sql

--changeset orlik:0016-pitch
--comment: The pitches a group plays on, to choose from when a match is created
CREATE TABLE pitch
(
    id         UUID                     NOT NULL,
    -- A group deleted for good takes its pitches along
    group_id   UUID                     NOT NULL,
    name       VARCHAR(60)              NOT NULL,
    address    VARCHAR(120),
    surface    VARCHAR(20)              NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by UUID                     NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_by UUID                     NOT NULL,
    version    BIGINT                   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT pitch_group_fk FOREIGN KEY (group_id) REFERENCES player_group (id) ON DELETE CASCADE,
    CONSTRAINT pitch_created_by_fk FOREIGN KEY (created_by) REFERENCES account (id),
    CONSTRAINT pitch_updated_by_fk FOREIGN KEY (updated_by) REFERENCES account (id),
    CONSTRAINT pitch_surface_ck CHECK (surface IN ('GRASS', 'ARTIFICIAL_GRASS', 'INDOOR', 'SAND', 'OTHER'))
);

CREATE INDEX pitch_group_ix ON pitch (group_id);
--rollback DROP TABLE pitch;
