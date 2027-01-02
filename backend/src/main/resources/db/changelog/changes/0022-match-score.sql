--liquibase formatted sql

--changeset orlik:0022-match-score
--comment: The result of a match of a group: typed in after the kick-off, for both teams or not at all
ALTER TABLE match
    ADD COLUMN score_home INTEGER,
    ADD COLUMN score_away INTEGER,
    ADD CONSTRAINT match_score_ck CHECK (num_nonnulls(score_home, score_away) IN (0, 2)
                                         AND score_home BETWEEN 0 AND 99 AND score_away BETWEEN 0 AND 99),
    ADD CONSTRAINT match_score_mode_ck CHECK (score_home IS NULL OR (mode = 'GROUP' AND status <> 'CANCELLED'));
--rollback ALTER TABLE match DROP CONSTRAINT match_score_mode_ck, DROP CONSTRAINT match_score_ck, DROP COLUMN score_home, DROP COLUMN score_away;
