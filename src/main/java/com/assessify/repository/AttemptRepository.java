package com.assessify.repository;

import com.assessify.dto.AttemptSummary;
import com.assessify.dto.StudentPerformance;
import com.assessify.enums.AttemptStatus;
import com.assessify.model.ExamAttempt;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * All SQL for the exam_attempts table. Attempt windows, scores and statuses are written by the server only.
 */
@Repository
public class AttemptRepository extends JdbcSupport {

    private static final RowMapper<ExamAttempt> MAPPER = (rs, rowNum) -> new ExamAttempt(
            rs.getLong("id"),
            rs.getLong("quiz_id"),
            rs.getLong("student_id"),
            rs.getInt("attempt_number"),
            AttemptStatus.valueOf(rs.getString("status")),
            rs.getObject("started_at", OffsetDateTime.class),
            rs.getObject("expires_at", OffsetDateTime.class),
            rs.getObject("submitted_at", OffsetDateTime.class),
            rs.getBigDecimal("score"),
            rs.getBigDecimal("max_score")
    );

    private static final RowMapper<AttemptSummary> SUMMARY_MAPPER = (rs, rowNum) -> new AttemptSummary(
            rs.getLong("id"),
            rs.getLong("quiz_id"),
            rs.getString("quiz_title"),
            rs.getString("student_name"),
            rs.getString("student_email"),
            rs.getInt("attempt_number"),
            AttemptStatus.valueOf(rs.getString("status")),
            rs.getObject("started_at", OffsetDateTime.class),
            rs.getObject("submitted_at", OffsetDateTime.class),
            rs.getBigDecimal("score"),
            rs.getBigDecimal("max_score")
    );

    private static final String SUMMARY_SELECT = """
            SELECT ea.id, ea.quiz_id, q.title AS quiz_title, u.full_name AS student_name, u.email AS student_email,
                   ea.attempt_number, ea.status, ea.started_at, ea.submitted_at, ea.score, ea.max_score
            FROM exam_attempts ea
            JOIN quizzes q ON q.id = ea.quiz_id
            JOIN users u ON u.id = ea.student_id
            """;

    public AttemptRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    public Optional<ExamAttempt> findById(long id) {
        return jdbc.query("SELECT * FROM exam_attempts WHERE id = ?", MAPPER, id).stream().findFirst();
    }

    public Optional<ExamAttempt> findByIdAndStudent(long id, long studentId) {
        return jdbc.query("SELECT * FROM exam_attempts WHERE id = ? AND student_id = ?",
                MAPPER, id, studentId).stream().findFirst();
    }

    /**
     * Row lock that serializes grading and submission of the same attempt.
     */
    public Optional<ExamAttempt> findByIdForUpdate(long id) {
        return jdbc.query("SELECT * FROM exam_attempts WHERE id = ? FOR UPDATE", MAPPER, id).stream().findFirst();
    }

    public Optional<ExamAttempt> findActive(long quizId, long studentId) {
        return jdbc.query("""
                SELECT * FROM exam_attempts
                WHERE quiz_id = ? AND student_id = ? AND status = 'IN_PROGRESS'
                """, MAPPER, quizId, studentId).stream().findFirst();
    }

    public List<ExamAttempt> findActiveByStudent(long studentId) {
        return jdbc.query("""
                SELECT * FROM exam_attempts WHERE student_id = ? AND status = 'IN_PROGRESS'
                ORDER BY started_at DESC
                """, MAPPER, studentId);
    }

    public int countByQuizAndStudent(long quizId, long studentId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM exam_attempts WHERE quiz_id = ? AND student_id = ?",
                Integer.class, quizId, studentId);
        return count == null ? 0 : count;
    }

    public long insert(long quizId, long studentId, int attemptNumber,
                       OffsetDateTime startedAt, OffsetDateTime expiresAt) {
        return insertReturningId("""
                INSERT INTO exam_attempts (quiz_id, student_id, attempt_number, status, started_at, expires_at)
                VALUES (?, ?, ?, 'IN_PROGRESS', ?, ?)
                """, quizId, studentId, attemptNumber, startedAt, expiresAt);
    }

    /**
     * Finalizes an attempt exactly once. The status guard makes repeated grading a no-op.
     */
    public int finalizeAttempt(long attemptId, AttemptStatus status, OffsetDateTime submittedAt,
                               BigDecimal score, BigDecimal maxScore) {
        return jdbc.update("""
                UPDATE exam_attempts
                SET status = ?, submitted_at = ?, score = ?, max_score = ?
                WHERE id = ? AND status = 'IN_PROGRESS'
                """, status.name(), submittedAt, score, maxScore, attemptId);
    }

    public List<Long> findExpiredIds(OffsetDateTime now, int limit) {
        return jdbc.queryForList("""
                SELECT id FROM exam_attempts
                WHERE status = 'IN_PROGRESS' AND expires_at <= ?
                ORDER BY expires_at
                LIMIT ?
                """, Long.class, now, limit);
    }

    public List<AttemptSummary> findSummariesByQuiz(long quizId, int limit, int offset) {
        return jdbc.query(SUMMARY_SELECT + """
                WHERE ea.quiz_id = ?
                ORDER BY ea.submitted_at DESC NULLS LAST, ea.started_at DESC
                LIMIT ? OFFSET ?
                """, SUMMARY_MAPPER, quizId, limit, offset);
    }

    /**
     * Removes every attempt of a student before the account is deleted. The attempt_answers rows go with
     * each attempt through the ON DELETE CASCADE foreign key, so no constraint blocks the deletion.
     */
    public int deleteByStudent(long studentId) {
        return jdbc.update("DELETE FROM exam_attempts WHERE student_id = ?", studentId);
    }

    public long countAll() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM exam_attempts", Long.class);
        return count == null ? 0 : count;
    }

    public long countByQuiz(long quizId) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM exam_attempts WHERE quiz_id = ?", Long.class, quizId);
        return count == null ? 0 : count;
    }

    public List<AttemptSummary> findActiveSummariesByStudent(long studentId) {
        return jdbc.query(SUMMARY_SELECT + """
                WHERE ea.student_id = ? AND ea.status = 'IN_PROGRESS'
                ORDER BY ea.started_at DESC
                """, SUMMARY_MAPPER, studentId);
    }

    /** PostgreSQL treats a null LIMIT as unbounded for the full history page. */
    public List<AttemptSummary> findRecentByStudent(long studentId, Integer limit) {
        return jdbc.query(SUMMARY_SELECT + """
                WHERE ea.student_id = ? AND ea.status <> 'IN_PROGRESS'
                ORDER BY ea.submitted_at DESC NULLS LAST, ea.started_at DESC
                LIMIT ?
                """, SUMMARY_MAPPER, studentId, limit);
    }

    public List<AttemptSummary> findRecentForTeacher(long teacherId, int limit) {
        return jdbc.query(SUMMARY_SELECT + """
                WHERE q.teacher_id = ?
                ORDER BY ea.started_at DESC
                LIMIT ?
                """, SUMMARY_MAPPER, teacherId, limit);
    }

    public Optional<AttemptSummary> findSummary(long attemptId) {
        return jdbc.query(SUMMARY_SELECT + " WHERE ea.id = ?", SUMMARY_MAPPER, attemptId).stream().findFirst();
    }

    /**
     * Every student with their attempt totals, for the administration panel. The LEFT JOIN keeps students
     * who have never attempted anything, so the panel can show who attempted and who did not.
     */
    public List<StudentPerformance> findStudentPerformance() {
        return jdbc.query("""
                SELECT u.id, u.full_name, u.email,
                       COUNT(ea.id) AS attempts,
                       COUNT(DISTINCT ea.quiz_id) AS exams_attempted,
                       COALESCE(ROUND(AVG(CASE WHEN ea.status <> 'IN_PROGRESS' AND ea.max_score > 0
                                                THEN ea.score * 100.0 / ea.max_score END), 1), 0)
                           AS average_percentage
                FROM users u
                LEFT JOIN exam_attempts ea ON ea.student_id = u.id
                WHERE u.role = 'STUDENT'
                GROUP BY u.id, u.full_name, u.email
                ORDER BY u.full_name, u.id
                """, (rs, rowNum) -> new StudentPerformance(
                rs.getLong("id"),
                rs.getString("full_name"),
                rs.getString("email"),
                rs.getLong("attempts"),
                rs.getLong("exams_attempted"),
                rs.getBigDecimal("average_percentage")));
    }
}
