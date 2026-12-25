package com.assessify.service;

import com.assessify.dto.QuestionRequest;
import com.assessify.exception.BusinessException;
import com.assessify.exception.ResourceNotFoundException;
import com.assessify.exception.UnauthorizedAccessException;
import com.assessify.model.AnswerOption;
import com.assessify.model.Question;
import com.assessify.model.Quiz;
import com.assessify.repository.AnswerOptionRepository;
import com.assessify.repository.AttemptAnswerRepository;
import com.assessify.repository.QuestionRepository;
import com.assessify.repository.QuizRepository;
import com.assessify.util.ValidationUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Question and option editing for draft examinations only. Correct answers live exclusively in the
 * answer_options table and are never accepted from the browser.
 */
@Service
public class QuestionService {

    private static final int REQUIRED_OPTIONS = 4;

    /** An examination must be worth at least this many marks before it may be published. */
    private static final BigDecimal MINIMUM_TOTAL_MARKS = new BigDecimal("10.00");

    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;

    public QuestionService(QuizRepository quizRepository,
                           QuestionRepository questionRepository,
                           AnswerOptionRepository answerOptionRepository,
                           AttemptAnswerRepository attemptAnswerRepository) {
        this.quizRepository = quizRepository;
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
        this.attemptAnswerRepository = attemptAnswerRepository;
    }

    @Transactional(readOnly = true)
    public List<Question> listQuestions(long quizId) {
        List<Question> questions = questionRepository.findByQuizId(quizId);
        if (questions.isEmpty()) {
            return List.of();
        }
        List<Long> ids = questions.stream().map(Question::id).toList();
        Map<Long, List<AnswerOption>> byQuestion = new LinkedHashMap<>();
        for (AnswerOption option : answerOptionRepository.findByQuestionIds(ids)) {
            byQuestion.computeIfAbsent(option.questionId(), key -> new ArrayList<>()).add(option);
        }
        return questions.stream()
                .map(question -> question.withOptions(byQuestion.getOrDefault(question.id(), List.of())))
                .toList();
    }

    /**
     * Structural checks required before publication. Each message names the question it refers to.
     */
    @Transactional(readOnly = true)
    public List<String> validationProblems(long quizId) {
        List<Question> questions = listQuestions(quizId);
        List<String> problems = new ArrayList<>();
        if (questions.isEmpty()) {
            problems.add("Add at least one question.");
            return problems;
        }
        for (Question question : questions) {
            String label = "Question " + question.position();
            if (ValidationUtils.trimToEmpty(question.questionText()).length() < 5) {
                problems.add(label + " needs at least 5 characters of text.");
            }
            if (question.points() == null || question.points().signum() <= 0) {
                problems.add(label + " must have positive marks.");
            }
            long nonBlankOptions = question.options().stream()
                    .filter(option -> !ValidationUtils.trimToEmpty(option.optionText()).isEmpty())
                    .count();
            if (question.options().size() != REQUIRED_OPTIONS || nonBlankOptions != REQUIRED_OPTIONS) {
                problems.add(label + " must have exactly four non-empty options.");
            }
            long correct = question.options().stream().filter(AnswerOption::correct).count();
            if (correct != 1) {
                problems.add(label + " must have exactly one correct option.");
            }
        }
        BigDecimal total = questions.stream()
                .map(Question::points)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(MINIMUM_TOTAL_MARKS) < 0) {
            problems.add("The examination is worth " + total.stripTrailingZeros().toPlainString()
                    + " marks; at least " + MINIMUM_TOTAL_MARKS.stripTrailingZeros().toPlainString()
                    + " marks are required before publishing.");
        }
        return problems;
    }

    @Transactional
    public long addQuestion(long teacherId, long quizId, QuestionRequest request) {
        requireEditableQuiz(quizId, teacherId);
        int position = questionRepository.nextPosition(quizId);
        long questionId = questionRepository.insert(quizId,
                ValidationUtils.trimToEmpty(request.getQuestionText()),
                position,
                request.getPoints());

        List<String> options = request.optionTexts();
        for (int index = 0; index < options.size(); index++) {
            answerOptionRepository.insert(questionId,
                    ValidationUtils.trimToEmpty(options.get(index)),
                    index + 1,
                    request.getCorrectOption() == index + 1);
        }
        return questionId;
    }

    @Transactional
    public void updateQuestion(long teacherId, long quizId, long questionId, QuestionRequest request) {
        requireEditableQuiz(quizId, teacherId);
        questionRepository.findByIdAndQuiz(questionId, quizId)
                .orElseThrow(() -> ResourceNotFoundException.of("Question", questionId));

        questionRepository.update(questionId,
                ValidationUtils.trimToEmpty(request.getQuestionText()),
                request.getPoints());

        // Clear first, then upsert: the partial unique index never sees two correct rows at once.
        answerOptionRepository.clearCorrectFlags(questionId);
        List<String> options = request.optionTexts();
        for (int index = 0; index < options.size(); index++) {
            answerOptionRepository.upsert(questionId,
                    ValidationUtils.trimToEmpty(options.get(index)),
                    index + 1,
                    request.getCorrectOption() == index + 1);
        }
    }

    @Transactional
    public void deleteQuestion(long teacherId, long quizId, long questionId) {
        requireEditableQuiz(quizId, teacherId);
        questionRepository.findByIdAndQuiz(questionId, quizId)
                .orElseThrow(() -> ResourceNotFoundException.of("Question", questionId));
        if (attemptAnswerRepository.countReferencesToQuestion(questionId) > 0) {
            throw new BusinessException("This question already has student answers and cannot be removed.");
        }
        questionRepository.delete(questionId);
        renumber(questionRepository.orderedIds(quizId));
    }

    /**
     * Swaps a question with its neighbour. Positions are moved above the current range first so the
     * (quiz_id, position) unique constraint is never violated mid-update.
     */
    @Transactional
    public void moveQuestion(long teacherId, long quizId, long questionId, int direction) {
        requireEditableQuiz(quizId, teacherId);
        List<Long> ordered = new ArrayList<>(questionRepository.orderedIds(quizId));
        int index = ordered.indexOf(questionId);
        if (index < 0) {
            throw ResourceNotFoundException.of("Question", questionId);
        }
        int target = index + (direction < 0 ? -1 : 1);
        if (target < 0 || target >= ordered.size()) {
            return;
        }
        Collections.swap(ordered, index, target);
        questionRepository.shiftPositionsOutOfRange(quizId);
        renumber(ordered);
    }

    @Transactional(readOnly = true)
    public BigDecimal totalMarks(long quizId) {
        return questionRepository.totalPoints(quizId);
    }

    @Transactional(readOnly = true)
    public int questionCount(long quizId) {
        return questionRepository.countByQuiz(quizId);
    }

    private void renumber(List<Long> ordered) {
        int position = 1;
        for (Long id : ordered) {
            questionRepository.setPosition(id, position++);
        }
    }

    private Quiz requireEditableQuiz(long quizId, long teacherId) {
        Quiz quiz = quizRepository.findByIdForUpdate(quizId)
                .orElseThrow(() -> ResourceNotFoundException.of("Examination", quizId));
        if (quiz.teacherId() != teacherId) {
            throw UnauthorizedAccessException.notOwner("examination");
        }
        if (!quiz.status().isEditable()) {
            throw new BusinessException("Questions can only be changed while the examination is a draft.");
        }
        return quiz;
    }
}
