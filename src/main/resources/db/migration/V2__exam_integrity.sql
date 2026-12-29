-- Fail on pre-existing duplicates rather than silently discarding students' answers.
ALTER TABLE answers ADD CONSTRAINT uk_answer_attempt_question UNIQUE (attempt_id, question_id);
ALTER TABLE exam_attempts ADD COLUMN deadline DATETIME(6);
UPDATE exam_attempts SET deadline = TIMESTAMPADD(MINUTE,
    (SELECT duration FROM exams WHERE exams.id = exam_attempts.exam_id), start_time);
ALTER TABLE exam_attempts MODIFY COLUMN deadline DATETIME(6) NOT NULL;
CREATE INDEX idx_attempt_expiry ON exam_attempts(status, deadline);
CREATE INDEX idx_attempt_student_exam ON exam_attempts(student_id, exam_id, status);
CREATE INDEX idx_exam_status ON exams(status);
