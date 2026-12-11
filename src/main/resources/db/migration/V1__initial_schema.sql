-- Assessify: six-table normalized schema (3NF) for a role-based assessment engine.
-- Identifiers are surrogate BIGSERIAL keys; every mutable relation is held in exactly one table.

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    full_name     VARCHAR(120) NOT NULL,
    email         VARCHAR(180) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(16)  NOT NULL,
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('TEACHER', 'STUDENT')),
    CONSTRAINT ck_users_name_length CHECK (char_length(btrim(full_name)) BETWEEN 2 AND 120),
    CONSTRAINT ck_users_email_normalized CHECK (email = lower(email))
);

CREATE INDEX idx_users_role ON users (role);

CREATE TABLE quizzes (
    id               BIGSERIAL PRIMARY KEY,
    teacher_id       BIGINT       NOT NULL,
    title            VARCHAR(150) NOT NULL,
    description      VARCHAR(2000) NOT NULL DEFAULT '',
    duration_minutes INTEGER      NOT NULL,
    max_attempts     INTEGER      NOT NULL DEFAULT 1,
    status           VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at     TIMESTAMPTZ,
    CONSTRAINT fk_quizzes_teacher FOREIGN KEY (teacher_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_quizzes_title_length CHECK (char_length(btrim(title)) BETWEEN 3 AND 150),
    CONSTRAINT ck_quizzes_duration CHECK (duration_minutes BETWEEN 1 AND 480),
    CONSTRAINT ck_quizzes_max_attempts CHECK (max_attempts BETWEEN 1 AND 10),
    CONSTRAINT ck_quizzes_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT ck_quizzes_published_at CHECK (
        (status = 'DRAFT' AND published_at IS NULL) OR (status <> 'DRAFT')
    )
);

CREATE INDEX idx_quizzes_teacher ON quizzes (teacher_id, status);
CREATE INDEX idx_quizzes_status ON quizzes (status, published_at DESC);

CREATE TABLE questions (
    id            BIGSERIAL PRIMARY KEY,
    quiz_id       BIGINT        NOT NULL,
    question_text VARCHAR(1000) NOT NULL,
    position      INTEGER       NOT NULL,
    points        NUMERIC(5, 2) NOT NULL,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT fk_questions_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes (id) ON DELETE CASCADE,
    CONSTRAINT uq_questions_position UNIQUE (quiz_id, position),
    CONSTRAINT uq_questions_identity UNIQUE (quiz_id, id),
    CONSTRAINT ck_questions_text_length CHECK (char_length(btrim(question_text)) BETWEEN 5 AND 1000),
    CONSTRAINT ck_questions_points CHECK (points > 0 AND points <= 100),
    CONSTRAINT ck_questions_position CHECK (position > 0)
);

CREATE INDEX idx_questions_quiz ON questions (quiz_id, position);

CREATE TABLE answer_options (
    id          BIGSERIAL PRIMARY KEY,
    question_id BIGINT       NOT NULL,
    option_text VARCHAR(500) NOT NULL,
    position    INTEGER      NOT NULL,
    is_correct  BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_answer_options_question FOREIGN KEY (question_id) REFERENCES questions (id) ON DELETE CASCADE,
    CONSTRAINT uq_answer_options_position UNIQUE (question_id, position),
    -- Composite identity lets attempt_answers prove an option really belongs to its question.
    CONSTRAINT uq_answer_options_identity UNIQUE (question_id, id),
    CONSTRAINT ck_answer_options_text CHECK (char_length(btrim(option_text)) BETWEEN 1 AND 500),
    CONSTRAINT ck_answer_options_position CHECK (position BETWEEN 1 AND 4)
);

-- At most one correct option per question, enforced by the database itself.
CREATE UNIQUE INDEX uq_answer_options_single_correct
    ON answer_options (question_id)
    WHERE is_correct;

CREATE INDEX idx_answer_options_question ON answer_options (question_id, position);

CREATE TABLE exam_attempts (
    id             BIGSERIAL PRIMARY KEY,
    quiz_id        BIGINT        NOT NULL,
    student_id     BIGINT        NOT NULL,
    attempt_number INTEGER       NOT NULL,
    status         VARCHAR(16)   NOT NULL,
    started_at     TIMESTAMPTZ   NOT NULL,
    expires_at     TIMESTAMPTZ   NOT NULL,
    submitted_at   TIMESTAMPTZ,
    score          NUMERIC(8, 2),
    max_score      NUMERIC(8, 2),
    CONSTRAINT fk_exam_attempts_quiz FOREIGN KEY (quiz_id) REFERENCES quizzes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_exam_attempts_student FOREIGN KEY (student_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT uq_exam_attempts_number UNIQUE (quiz_id, student_id, attempt_number),
    CONSTRAINT ck_exam_attempts_status CHECK (status IN ('IN_PROGRESS', 'SUBMITTED', 'EXPIRED')),
    CONSTRAINT ck_exam_attempts_attempt_number CHECK (attempt_number > 0),
    CONSTRAINT ck_exam_attempts_window CHECK (expires_at > started_at),
    CONSTRAINT ck_exam_attempts_score CHECK (score IS NULL OR score >= 0),
    CONSTRAINT ck_exam_attempts_max_score CHECK (max_score IS NULL OR max_score >= 0),
    CONSTRAINT ck_exam_attempts_finalized CHECK (
        (status = 'IN_PROGRESS' AND submitted_at IS NULL)
        OR (status <> 'IN_PROGRESS' AND submitted_at IS NOT NULL AND score IS NOT NULL AND max_score IS NOT NULL)
    )
);

-- A student can never hold two live attempts for the same quiz.
CREATE UNIQUE INDEX uq_exam_attempts_single_active
    ON exam_attempts (quiz_id, student_id)
    WHERE status = 'IN_PROGRESS';

CREATE INDEX idx_exam_attempts_student ON exam_attempts (student_id, status, submitted_at DESC);
CREATE INDEX idx_exam_attempts_quiz ON exam_attempts (quiz_id, status, submitted_at DESC);
CREATE INDEX idx_exam_attempts_expiry ON exam_attempts (expires_at) WHERE status = 'IN_PROGRESS';

CREATE TABLE attempt_answers (
    id                 BIGSERIAL PRIMARY KEY,
    attempt_id         BIGINT        NOT NULL,
    question_id        BIGINT        NOT NULL,
    selected_option_id BIGINT,
    is_correct         BOOLEAN,
    awarded_points     NUMERIC(6, 2) NOT NULL DEFAULT 0,
    answered_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT fk_attempt_answers_attempt FOREIGN KEY (attempt_id) REFERENCES exam_attempts (id) ON DELETE CASCADE,
    CONSTRAINT fk_attempt_answers_question FOREIGN KEY (question_id) REFERENCES questions (id) ON DELETE RESTRICT,
    -- Referential proof that the chosen option belongs to the answered question.
    CONSTRAINT fk_attempt_answers_option FOREIGN KEY (question_id, selected_option_id)
        REFERENCES answer_options (question_id, id) ON DELETE RESTRICT,
    CONSTRAINT uq_attempt_answers_question UNIQUE (attempt_id, question_id),
    CONSTRAINT ck_attempt_answers_points CHECK (awarded_points >= 0),
    -- Only a real selection may be graded as correct; unanswered rows stay is_correct = false.
    CONSTRAINT ck_attempt_answers_correct CHECK (is_correct IS NOT TRUE OR selected_option_id IS NOT NULL)
);

CREATE INDEX idx_attempt_answers_attempt ON attempt_answers (attempt_id);
CREATE INDEX idx_attempt_answers_question ON attempt_answers (question_id);
