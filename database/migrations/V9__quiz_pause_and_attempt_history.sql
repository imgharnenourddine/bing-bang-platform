ALTER TABLE quiz_sessions ADD COLUMN paused_at TIMESTAMPTZ;
ALTER TABLE quiz_sessions ADD COLUMN archived_at TIMESTAMPTZ;
ALTER TABLE quiz_sessions ADD CONSTRAINT quiz_pause_active_only CHECK (paused_at IS NULL OR (status = 'QUESTION_ACTIVE' AND paused_at >= question_opened_at AND paused_at < question_deadline));
CREATE UNIQUE INDEX quiz_one_current_session ON quiz_sessions ((true)) WHERE archived_at IS NULL;
