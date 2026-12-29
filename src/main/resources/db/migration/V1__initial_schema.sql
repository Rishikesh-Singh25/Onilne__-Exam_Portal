CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL,
    password VARCHAR(255) NOT NULL,
    role ENUM('ROLE_ADMIN', 'ROLE_STUDENT') NOT NULL,
    created_at DATETIME(6),
    CONSTRAINT uk_users_email UNIQUE (email)
);
CREATE TABLE exams (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(255) NOT NULL,
    description VARCHAR(1000),
    duration INT NOT NULL,
    total_marks INT,
    passing_marks INT NOT NULL,
    status ENUM('DRAFT', 'PUBLISHED') NOT NULL,
    created_at DATETIME(6)
);
CREATE TABLE questions (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    question_text VARCHAR(1000) NOT NULL,
    marks INT NOT NULL,
    correct_option VARCHAR(255) NOT NULL,
    exam_id BIGINT NOT NULL,
    CONSTRAINT fk_question_exam FOREIGN KEY (exam_id) REFERENCES exams(id)
);
CREATE TABLE options (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    option_label VARCHAR(255) NOT NULL,
    option_text VARCHAR(500) NOT NULL,
    question_id BIGINT NOT NULL,
    CONSTRAINT fk_option_question FOREIGN KEY (question_id) REFERENCES questions(id)
);
CREATE TABLE exam_attempts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    student_id BIGINT NOT NULL,
    exam_id BIGINT NOT NULL,
    start_time DATETIME(6) NOT NULL,
    submit_time DATETIME(6),
    score INT,
    status ENUM('IN_PROGRESS', 'COMPLETED') NOT NULL,
    CONSTRAINT fk_attempt_student FOREIGN KEY (student_id) REFERENCES users(id),
    CONSTRAINT fk_attempt_exam FOREIGN KEY (exam_id) REFERENCES exams(id)
);
CREATE TABLE answers (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    attempt_id BIGINT NOT NULL,
    question_id BIGINT NOT NULL,
    selected_option VARCHAR(255),
    is_correct BOOLEAN,
    marks_obtained INT,
    CONSTRAINT fk_answer_attempt FOREIGN KEY (attempt_id) REFERENCES exam_attempts(id),
    CONSTRAINT fk_answer_question FOREIGN KEY (question_id) REFERENCES questions(id)
);
CREATE TABLE results (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    attempt_id BIGINT NOT NULL,
    total_questions INT,
    correct_answers INT,
    wrong_answers INT,
    total_marks INT,
    marks_obtained INT,
    percentage DOUBLE,
    result_status ENUM('PASS', 'FAIL') NOT NULL,
    created_at DATETIME(6),
    CONSTRAINT uk_result_attempt UNIQUE (attempt_id),
    CONSTRAINT fk_result_attempt FOREIGN KEY (attempt_id) REFERENCES exam_attempts(id)
);
