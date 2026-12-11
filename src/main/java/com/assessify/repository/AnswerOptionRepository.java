package com.assessify.repository;

import com.assessify.model.AnswerOption;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * All SQL for the answer_options table. The correct flag is only ever read by teacher previews and
 * by the grading engine, never by the student exam view.
 */
@Repository
public class AnswerOptionRepository extends JdbcSupport {

    private static final RowMapper<AnswerOption> MAPPER = (rs, rowNum) -> new AnswerOption(
            rs.getLong("id"),
            rs.getLong("question_id"),
            rs.getString("option_text"),
            rs.getInt("position"),
            rs.getBoolean("is_correct")
    );

    public AnswerOptionRepository(JdbcTemplate jdbc) {
        super(jdbc);
    }

    public List<AnswerOption> findByQuestionId(long questionId) {
        return jdbc.query("SELECT * FROM answer_options WHERE question_id = ? ORDER BY position",
                MAPPER, questionId);
    }

    public List<AnswerOption> findByQuizId(long quizId) {
        return jdbc.query("""
                SELECT ao.* FROM answer_options ao
                JOIN questions q ON q.id = ao.question_id
                WHERE q.quiz_id = ?
                ORDER BY ao.question_id, ao.position
                """, MAPPER, quizId);
    }

    public List<AnswerOption> findByQuestionIds(Collection<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(questionIds.size(), "?"));
        return jdbc.query("SELECT * FROM answer_options WHERE question_id IN (" + placeholders + ")"
                + " ORDER BY question_id, position", MAPPER, questionIds.toArray());
    }

    public Optional<AnswerOption> findById(long id) {
        return jdbc.query("SELECT * FROM answer_options WHERE id = ?", MAPPER, id).stream().findFirst();
    }

    public void insert(long questionId, String optionText, int position, boolean correct) {
        jdbc.update("""
                INSERT INTO answer_options (question_id, option_text, position, is_correct)
                VALUES (?, ?, ?, ?)
                """, questionId, optionText, position, correct);
    }

    /**
     * Inserts or rewrites the option at a given position. Option ids stay stable, so attempt_answers
     * that already reference them remain valid.
     */
    public void upsert(long questionId, String optionText, int position, boolean correct) {
        jdbc.update("""
                INSERT INTO answer_options (question_id, option_text, position, is_correct)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (question_id, position)
                DO UPDATE SET option_text = EXCLUDED.option_text, is_correct = EXCLUDED.is_correct
                """, questionId, optionText, position, correct);
    }

    public void clearCorrectFlags(long questionId) {
        jdbc.update("UPDATE answer_options SET is_correct = FALSE WHERE question_id = ?", questionId);
    }

    public int countByQuestion(long questionId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM answer_options WHERE question_id = ?", Integer.class, questionId);
        return count == null ? 0 : count;
    }

    public int countCorrect(long questionId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM answer_options WHERE question_id = ? AND is_correct", Integer.class, questionId);
        return count == null ? 0 : count;
    }

    public Optional<AnswerOption> findCorrectOption(long questionId) {
        return jdbc.query("SELECT * FROM answer_options WHERE question_id = ? AND is_correct",
                MAPPER, questionId).stream().findFirst();
    }

    /**
     * question_id -> correct option id, for the whole quiz, in one query.
     */
    public Map<Long, Long> correctOptionIdsByQuiz(long quizId) {
        Map<Long, Long> result = new HashMap<>();
        jdbc.query("""
                SELECT ao.question_id, ao.id
                FROM answer_options ao
                JOIN questions q ON q.id = ao.question_id
                WHERE q.quiz_id = ? AND ao.is_correct
                """, rs -> {
            result.put(rs.getLong("question_id"), rs.getLong("id"));
        }, quizId);
        return result;
    }
}
