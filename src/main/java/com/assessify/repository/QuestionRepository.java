package com.assessify.repository;

import com.assessify.model.Question;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * All SQL for the questions table. Options are loaded separately and joined in the service layer.
 */
@Repository
public class QuestionRepository extends JdbcSupport {

    private static final RowMapper<Question> MAPPER = (rs, rowNum) -> new Question(
            rs.getLong("id"),
            rs.getLong("quiz_id"),
            rs.getString("question_text"),
            rs.getInt("position"),
            rs.getBigDecimal("points"),
            rs.getObject("created_at", OffsetDateTime.class),
            List.of()
    );

    public QuestionRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    public List<Question> findByQuizId(long quizId) {
        return jdbc.query("""
                SELECT * FROM questions WHERE quiz_id = ? ORDER BY position
                """, MAPPER, quizId);
    }

    public Optional<Question> findById(long id) {
        return jdbc.query("SELECT * FROM questions WHERE id = ?", MAPPER, id).stream().findFirst();
    }

    public Optional<Question> findByIdAndQuiz(long id, long quizId) {
        return jdbc.query("SELECT * FROM questions WHERE id = ? AND quiz_id = ?", MAPPER, id, quizId)
                .stream().findFirst();
    }

    public long insert(long quizId, String questionText, int position, BigDecimal points) {
        return insertReturningId("""
                INSERT INTO questions (quiz_id, question_text, position, points)
                VALUES (?, ?, ?, ?)
                """, quizId, questionText, position, points);
    }

    public int update(long id, String questionText, BigDecimal points) {
        return jdbc.update("UPDATE questions SET question_text = ?, points = ? WHERE id = ?",
                questionText, points, id);
    }

    public int delete(long id) {
        return jdbc.update("DELETE FROM questions WHERE id = ?", id);
    }

    public int nextPosition(long quizId) {
        Integer next = jdbc.queryForObject(
                "SELECT COALESCE(MAX(position), 0) + 1 FROM questions WHERE quiz_id = ?", Integer.class, quizId);
        return next == null ? 1 : next;
    }

    public int countByQuiz(long quizId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM questions WHERE quiz_id = ?", Integer.class, quizId);
        return count == null ? 0 : count;
    }

    public long countAll() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM questions", Long.class);
        return count == null ? 0 : count;
    }

    public BigDecimal totalPoints(long quizId) {
        BigDecimal total = jdbc.queryForObject(
                "SELECT COALESCE(SUM(points), 0) FROM questions WHERE quiz_id = ?", BigDecimal.class, quizId);
        return total == null ? BigDecimal.ZERO : total;
    }

    public List<Long> orderedIds(long quizId) {
        return jdbc.queryForList("SELECT id FROM questions WHERE quiz_id = ? ORDER BY position",
                Long.class, quizId);
    }

    /**
     * Moves every position of a quiz far out of the way first. Adding a constant preserves uniqueness,
     * and the offset keeps positions positive so the (quiz_id, position) constraint and the
     * position > 0 check stay satisfiable while a re-order is being applied.
     */
    public void shiftPositionsOutOfRange(long quizId) {
        jdbc.update("UPDATE questions SET position = position + 1000 WHERE quiz_id = ?", quizId);
    }

    public void setPosition(long questionId, int position) {
        jdbc.update("UPDATE questions SET position = ? WHERE id = ?", position, questionId);
    }
}
