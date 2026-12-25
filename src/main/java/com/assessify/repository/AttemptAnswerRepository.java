package com.assessify.repository;

import com.assessify.model.AttemptAnswer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * All SQL for the attempt_answers table. Students only ever write selected_option_id; grading columns
 * are written exclusively by the grading engine.
 */
@Repository
public class AttemptAnswerRepository extends JdbcSupport {

    private static final RowMapper<AttemptAnswer> MAPPER = (rs, rowNum) -> new AttemptAnswer(
            rs.getLong("id"),
            rs.getLong("attempt_id"),
            rs.getLong("question_id"),
            (Long) rs.getObject("selected_option_id", Long.class),
            (Boolean) rs.getObject("is_correct", Boolean.class),
            rs.getBigDecimal("awarded_points"),
            rs.getObject("answered_at", OffsetDateTime.class),
            rs.getLong("revision")
    );

    public AttemptAnswerRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    public List<AttemptAnswer> findByAttempt(long attemptId) {
        return jdbc.query("SELECT * FROM attempt_answers WHERE attempt_id = ? ORDER BY question_id",
                MAPPER, attemptId);
    }

    public Optional<AttemptAnswer> find(long attemptId, long questionId) {
        return jdbc.query("SELECT * FROM attempt_answers WHERE attempt_id = ? AND question_id = ?",
                MAPPER, attemptId, questionId).stream().findFirst();
    }

    public void saveSelection(long attemptId, long questionId, Long optionId) {
        jdbc.update("""
                INSERT INTO attempt_answers (attempt_id, question_id, selected_option_id, revision)
                VALUES (?, ?, ?, 1)
                ON CONFLICT (attempt_id, question_id)
                DO UPDATE SET selected_option_id = EXCLUDED.selected_option_id, answered_at = now(),
                              revision = attempt_answers.revision + 1
                """, attemptId, questionId, optionId);
    }

    /**
     * Writes the grading verdict for one question, creating the row for unanswered questions too.
     */
    public void saveGrading(long attemptId, long questionId, Long optionId, boolean correct, BigDecimal awarded) {
        jdbc.update("""
                INSERT INTO attempt_answers (attempt_id, question_id, selected_option_id, is_correct, awarded_points)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (attempt_id, question_id)
                DO UPDATE SET is_correct = EXCLUDED.is_correct, awarded_points = EXCLUDED.awarded_points
                """, attemptId, questionId, optionId, correct, awarded);
    }

    public int countAnswered(long attemptId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM attempt_answers WHERE attempt_id = ? AND selected_option_id IS NOT NULL
                """, Integer.class, attemptId);
        return count == null ? 0 : count;
    }

    public int countReferencesToQuestion(long questionId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM attempt_answers WHERE question_id = ?", Integer.class, questionId);
        return count == null ? 0 : count;
    }
}
