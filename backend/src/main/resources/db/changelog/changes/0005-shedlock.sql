--liquibase formatted sql

--changeset orlik:0005-shedlock
--comment: ShedLock: one row per background job, held by the instance that runs it
CREATE TABLE shedlock
(
    name       VARCHAR(64)              NOT NULL,
    lock_until TIMESTAMP WITH TIME ZONE NOT NULL,
    locked_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    locked_by  VARCHAR(255)             NOT NULL,
    PRIMARY KEY (name)
);
--rollback DROP TABLE shedlock;
