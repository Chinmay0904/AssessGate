package com.assessify.repository;

import com.assessify.dto.QuizSummary;
import com.assessify.enums.QuizStatus;
import com.assessify.model.Quiz;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * All SQL for the quizzes table. Question counts and totals are derived with an aggregate sub-select
 * so nothing redundant is stored.
 */
@Repository
public class QuizRepository extends JdbcSupport {

    private static final String SUMMARY_COLUMNS = """
            SELECT q.id, q.title, q.description, q.duration_minutes, q.max_attempts, q.status,
                   q.published_at, q.created_at, u.full_name AS teacher_name,
                   COALESCE(s.question_count, 0) AS question_count,
                   COALESCE(s.total_marks, 0)    AS total_marks
            FROM quizzes q
            JOIN users u ON u.id = q.teacher_id
            LEFT JOIN (SELECT quiz_id, COUNT(*) AS question_count, COALESCE(SUM(points), 0) AS total_marks
                       FROM questions GROUP BY quiz_id) s ON s.quiz_id = q.id
            """;

    private static final RowMapper<Quiz> QUIZ_MAPPER = (rs, rowNum) -> new Quiz(
            rs.getLong("id"),
            rs.getLong("teacher_id"),
            rs.getString("teacher_name"),
            rs.getString("title"),
            rs.getString("description"),
            rs.getInt("duration_minutes"),
            rs.getInt("max_attempts"),
            QuizStatus.valueOf(rs.getString("status")),
            rs.getObject("created_at", OffsetDateTime.class),
            rs.getObject("updated_at", OffsetDateTime.class),
            rs.getObject("published_at", OffsetDateTime.class)
    );

    /** Teacher owned rows carry no student attempt counters. */
    private static final RowMapper<QuizSummary> TEACHER_SUMMARY_MAPPER = (rs, rowNum) -> new QuizSummary(
            rs.getLong("id"),
            rs.getString("title"),
            rs.getString("description"),
            rs.getString("teacher_name"),
            rs.getInt("duration_minutes"),
            rs.getInt("max_attempts"),
            rs.getString("status"),
            rs.getObject("published_at", OffsetDateTime.class),
            rs.getObject("created_at", OffsetDateTime.class),
            rs.getInt("question_count"),
            rs.getBigDecimal("total_marks"),
            0,
            null
    );

    private static final RowMapper<QuizSummary> SUMMARY_MAPPER = (rs, rowNum) -> new QuizSummary(
            rs.getLong("id"),
            rs.getString("title"),
            rs.getString("description"),
            rs.getString("teacher_name"),
            rs.getInt("duration_minutes"),
            rs.getInt("max_attempts"),
            rs.getString("status"),
            rs.getObject("published_at", OffsetDateTime.class),
            rs.getObject("created_at", OffsetDateTime.class),
            rs.getInt("question_count"),
            rs.getBigDecimal("total_marks"),
            rs.getInt("attempts_used"),
            (Long) rs.getObject("active_attempt_id", Long.class)
    );

    public QuizRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    public long insert(long teacherId, String title, String description, int durationMinutes, int maxAttempts) {
        return insertReturningId("""
                INSERT INTO quizzes (teacher_id, title, description, duration_minutes, max_attempts, status)
                VALUES (?, ?, ?, ?, ?, 'DRAFT')
                """, teacherId, title, description, durationMinutes, maxAttempts);
    }

    public int update(long id, String title, String description, int durationMinutes, int maxAttempts) {
        return jdbc.update("""
                UPDATE quizzes
                SET title = ?, description = ?, duration_minutes = ?, max_attempts = ?, updated_at = now()
                WHERE id = ?
                """, title, description, durationMinutes, maxAttempts, id);
    }

    public Optional<Quiz> findById(long id) {
        return jdbc.query("""
                SELECT q.*, u.full_name AS teacher_name
                FROM quizzes q JOIN users u ON u.id = q.teacher_id
                WHERE q.id = ?
                """, QUIZ_MAPPER, id).stream().findFirst();
    }

    /**
     * Row lock used when publishing so two concurrent publications cannot interleave.
     */
    public Optional<Quiz> findByIdForUpdate(long id) {
        return jdbc.query("""
                SELECT q.*, u.full_name AS teacher_name
                FROM quizzes q JOIN users u ON u.id = q.teacher_id
                WHERE q.id = ?
                FOR UPDATE OF q
                """, QUIZ_MAPPER, id).stream().findFirst();
    }

    public List<QuizSummary> findSummariesByTeacher(long teacherId) {
        return jdbc.query(SUMMARY_COLUMNS + """
                WHERE q.teacher_id = ?
                ORDER BY q.created_at DESC, q.id DESC
                """, TEACHER_SUMMARY_MAPPER, teacherId);
    }

    /**
     * Published quizzes visible to a student, together with their own attempt counters.
     */
    public List<QuizSummary> findPublishedForStudent(long studentId) {
        return jdbc.query("""
                SELECT q.id, q.title, q.description, q.duration_minutes, q.max_attempts, q.status,
                       q.published_at, q.created_at, u.full_name AS teacher_name,
                       COALESCE(s.question_count, 0) AS question_count,
                       COALESCE(s.total_marks, 0)    AS total_marks,
                       COALESCE(a.attempts_used, 0)  AS attempts_used,
                       a.active_attempt_id
                FROM quizzes q
                JOIN users u ON u.id = q.teacher_id
                LEFT JOIN (SELECT quiz_id, COUNT(*) AS question_count, COALESCE(SUM(points), 0) AS total_marks
                           FROM questions GROUP BY quiz_id) s ON s.quiz_id = q.id
                LEFT JOIN (SELECT quiz_id,
                                  COUNT(*) AS attempts_used,
                                  MAX(CASE WHEN status = 'IN_PROGRESS' THEN id END) AS active_attempt_id
                           FROM exam_attempts
                           WHERE student_id = ?
                           GROUP BY quiz_id) a ON a.quiz_id = q.id
                WHERE q.status = 'PUBLISHED'
                ORDER BY q.published_at DESC NULLS LAST, q.id DESC
                """, SUMMARY_MAPPER, studentId);
    }

    public List<QuizSummary> findPublishedSummaries() {
        return jdbc.query(SUMMARY_COLUMNS + """
                WHERE q.status = 'PUBLISHED'
                ORDER BY q.published_at DESC NULLS LAST, q.id DESC
                """, TEACHER_SUMMARY_MAPPER);
    }

    /**
     * Used by the demo seeder to stay idempotent: a teacher never owns two examinations with one title.
     */
    public Optional<Long> findIdByTeacherAndTitle(long teacherId, String title) {
        return jdbc.query("SELECT id FROM quizzes WHERE teacher_id = ? AND title = ?",
                (rs, rowNum) -> rs.getLong("id"), teacherId, title).stream().findFirst();
    }

    public int updateStatus(long id, QuizStatus status) {
        return jdbc.update("""
                UPDATE quizzes
                SET status = ?,
                    updated_at = now(),
                    published_at = CASE WHEN ? = 'DRAFT' THEN NULL ELSE COALESCE(published_at, now()) END
                WHERE id = ?
                """, status.name(), status.name(), id);
    }

    public long countAll() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM quizzes", Long.class);
        return count == null ? 0 : count;
    }

    public long countByTeacher(long teacherId) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM quizzes WHERE teacher_id = ?", Long.class, teacherId);
        return count == null ? 0 : count;
    }

    public long countByTeacherAndStatus(long teacherId, QuizStatus status) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM quizzes WHERE teacher_id = ? AND status = ?",
                Long.class, teacherId, status.name());
        return count == null ? 0 : count;
    }

    /** Both dashboard attempt counters, so the page needs a single statement instead of two. */
    public record AttemptCounts(long total, long finalized) {
    }

    public AttemptCounts attemptCountsForTeacher(long teacherId) {
        AttemptCounts counts = jdbc.queryForObject("""
                SELECT COUNT(*) AS total,
                       COUNT(*) FILTER (WHERE ea.status <> 'IN_PROGRESS') AS finalized
                FROM exam_attempts ea
                JOIN quizzes q ON q.id = ea.quiz_id
                WHERE q.teacher_id = ?
                """, (rs, rowNum) -> new AttemptCounts(rs.getLong("total"), rs.getLong("finalized")),
                teacherId);
        return counts == null ? new AttemptCounts(0, 0) : counts;
    }

    public boolean hasAttempts(long quizId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM exam_attempts WHERE quiz_id = ?)", Boolean.class, quizId);
        return Boolean.TRUE.equals(exists);
    }

    public int deleteDraft(long quizId) {
        return jdbc.update("DELETE FROM quizzes WHERE id = ? AND status = 'DRAFT'", quizId);
    }
}
