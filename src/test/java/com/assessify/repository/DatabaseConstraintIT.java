package com.assessify.repository;

import com.assessify.enums.QuizStatus;
import com.assessify.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies that the schema itself protects integrity, independently of the service layer.
 */
@DisplayName("Database constraints")
class DatabaseConstraintIT extends IntegrationTestBase {

    @Test
    @DisplayName("emails are unique")
    void uniqueEmailIsEnforced() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO users (full_name, email, password_hash, role) VALUES (?, ?, ?, ?)",
                "Duplicate Student", student.email(), "$2a$10$hash", "STUDENT"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("only one correct option per question is allowed")
    void singleCorrectOptionIndexIsEnforced() {
        long quizId = newQuiz(teacher.id(), "Constraint quiz", 20, 1);
        long questionId = addQuestion(quizId, 1, "Which one is correct?", "1.00", 1);

        assertThatThrownBy(() -> answerOptionRepository.insert(questionId, "Second correct", 4, true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("a student cannot hold two simultaneous active attempts")
    void singleActiveAttemptIndexIsEnforced() {
        long quizId = newQuiz(teacher.id(), "Race quiz", 20, 3);
        addQuestion(quizId, 1, "Some question text", "1.00", 1);
        publish(quizId);

        attemptRepository.insert(quizId, student.id(), 1, OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(20));

        assertThatThrownBy(() -> attemptRepository.insert(quizId, student.id(), 2,
                OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(20)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("an answer option must belong to the answered question")
    void compositeForeignKeyProtectsOptionOwnership() {
        long quizId = newQuiz(teacher.id(), "FK quiz", 20, 1);
        long firstQuestion = addQuestion(quizId, 1, "First question text", "1.00", 1);
        long secondQuestion = addQuestion(quizId, 2, "Second question text", "1.00", 1);
        long foreignOption = optionId(secondQuestion, 1);

        long attemptId = attemptRepository.insert(quizId, student.id(), 1,
                OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(20));

        assertThatThrownBy(() -> attemptAnswerRepository.saveSelection(attemptId, firstQuestion, foreignOption))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("question marks must be positive")
    void positivePointsCheckIsEnforced() {
        long quizId = newQuiz(teacher.id(), "Points quiz", 20, 1);

        assertThatThrownBy(() -> questionRepository.insert(quizId, "Negative marks question", 1,
                new BigDecimal("-1.00")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("question positions are unique inside an examination")
    void uniqueQuestionPositionIsEnforced() {
        long quizId = newQuiz(teacher.id(), "Position quiz", 20, 1);
        addQuestion(quizId, 1, "First question text", "1.00", 1);

        assertThatThrownBy(() -> addQuestion(quizId, 1, "Duplicate position question", "1.00", 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("an attempt must expire after it starts")
    void attemptWindowCheckIsEnforced() {
        long quizId = newQuiz(teacher.id(), "Window quiz", 20, 1);

        assertThatThrownBy(() -> attemptRepository.insert(quizId, student.id(), 1,
                OffsetDateTime.now(), OffsetDateTime.now().minusMinutes(5)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("duplicate attempts numbers for one student are rejected")
    void uniqueAttemptNumberIsEnforced() {
        long quizId = newQuiz(teacher.id(), "Attempt numbering", 20, 3);
        OffsetDateTime now = OffsetDateTime.now();
        attemptRepository.insert(quizId, student.id(), 1, now, now.plusMinutes(10));

        assertThatThrownBy(() -> attemptRepository.insert(quizId, student.id(), 1, now, now.plusMinutes(10)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("an invalid role value is rejected by the check constraint")
    void roleCheckIsEnforced() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO users (full_name, email, password_hash, role) VALUES (?, ?, ?, ?)",
                "Bad Role", "badrole." + uniqueSuffix() + "@assessify.test", "$2a$10$hash", "ADMIN"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("a quiz cannot point at a non-existent teacher")
    void foreignKeyToTeacherIsEnforced() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO quizzes (teacher_id, title, duration_minutes, max_attempts, status)
                VALUES (?, ?, ?, ?, 'DRAFT')
                """, 999_999L, "Orphan quiz", 20, 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("question rows are cascade deleted with their draft quiz, attempts are not")
    void deleteBehaviourIsCorrect() {
        long quizId = newQuiz(teacher.id(), "Delete behaviour", 20, 1);
        addQuestion(quizId, 1, "Question that will vanish", "1.00", 1);

        assertThat(questionRepository.countByQuiz(quizId)).isEqualTo(1);
        jdbcTemplate.update("DELETE FROM quizzes WHERE id = ?", quizId);
        assertThat(questionRepository.countByQuiz(quizId)).isZero();
    }

    @Test
    @DisplayName("attempts prevent deletion of the quiz they belong to")
    void attemptsProtectQuizHistory() {
        long quizId = newQuiz(teacher.id(), "History quiz", 20, 1);
        addQuestion(quizId, 1, "Question preserved by history", "1.00", 1);
        publish(quizId);
        attemptRepository.insert(quizId, student.id(), 1, OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(10));

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM quizzes WHERE id = ?", quizId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
