-- Archived in-progress attempts remain historical records and must not block
-- the single active current attempt.
DROP INDEX quiz_one_active_session;
CREATE UNIQUE INDEX quiz_one_active_session ON quiz_sessions ((true))
    WHERE archived_at IS NULL AND status IN ('OPEN','QUESTION_ACTIVE','QUESTION_CLOSED');
