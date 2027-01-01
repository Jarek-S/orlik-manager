--liquibase formatted sql

--changeset orlik:0019-match-cancelled
--comment: A match of a group called off: it stays visible, with the reason, and nothing in it changes any more
ALTER TABLE match
    ADD COLUMN cancelled_at        TIMESTAMP WITH TIME ZONE,
    ADD COLUMN cancelled_by        UUID,
    ADD COLUMN cancellation_reason VARCHAR(200),
    DROP CONSTRAINT match_status_ck;
ALTER TABLE match
    ADD CONSTRAINT match_status_ck CHECK (status IN ('SCHEDULED', 'PLAYED', 'CANCELLED')),
    ADD CONSTRAINT match_cancelled_by_fk FOREIGN KEY (cancelled_by) REFERENCES account (id),
    ADD CONSTRAINT match_cancelled_ck CHECK (num_nonnulls(cancelled_at, cancelled_by)
                                             = CASE status WHEN 'CANCELLED' THEN 2 ELSE 0 END),
    ADD CONSTRAINT match_cancellation_reason_ck CHECK (status = 'CANCELLED' OR cancellation_reason IS NULL),
    ADD CONSTRAINT match_cancelled_mode_ck CHECK (status <> 'CANCELLED' OR mode = 'GROUP');
--rollback DELETE FROM match WHERE status = 'CANCELLED';
--rollback ALTER TABLE match DROP CONSTRAINT match_cancelled_mode_ck, DROP CONSTRAINT match_cancellation_reason_ck, DROP CONSTRAINT match_cancelled_ck, DROP CONSTRAINT match_status_ck, DROP COLUMN cancelled_at, DROP COLUMN cancelled_by, DROP COLUMN cancellation_reason;
--rollback ALTER TABLE match ADD CONSTRAINT match_status_ck CHECK (status IN ('SCHEDULED', 'PLAYED'));
