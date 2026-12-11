package com.assessify.service;

import com.assessify.config.AppProperties;
import com.assessify.dto.ResultResponse;
import com.assessify.enums.AttemptStatus;
import com.assessify.exception.BusinessException;
import com.assessify.exception.ResourceNotFoundException;
import com.assessify.exception.UnauthorizedAccessException;
import com.assessify.model.AnswerOption;
import com.assessify.model.AttemptAnswer;
import com.assessify.model.ExamAttempt;
import com.assessify.model.Question;
import com.assessify.model.Quiz;
import com.assessify.model.User;
import com.assessify.repository.AnswerOptionRepository;
import com.assessify.repository.AttemptAnswerRepository;
import com.assessify.repository.AttemptRepository;
import com.assessify.repository.QuestionRepository;
import com.assessify.repository.QuizRepository;
import com.assessify.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Builds result and review payloads. Correct answers are only joined once an attempt is finalized,
 * and only for the owning student or the teacher who owns the quiz.
 */
@Service
public class ResultService {

    private final AttemptRepository attemptRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final QuizRepository quizRepository;
    private final UserRepository userRepository;
    private final AppProperties appProperties;

    public ResultService(AttemptRepository attemptRepository,
                         AttemptAnswerRepository attemptAnswerRepository,
                         QuestionRepository questionRepository,
                         AnswerOptionRepository answerOptionRepository,
                         QuizRepository quizRepository,
                         UserRepository userRepository,
                         AppProperties appProperties) {
        this.attemptRepository = attemptRepository;
        this.attemptAnswerRepository = attemptAnswerRepository;
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
        this.quizRepository = quizRepository;
        this.userRepository = userRepository;
        this.appProperties = appProperties;
    }

    @Transactional(readOnly = true)
    public ResultResponse forStudent(long attemptId, long studentId) {
        ExamAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> ResourceNotFoundException.of("Attempt", attemptId));
        if (attempt.studentId() != studentId) {
            throw UnauthorizedAccessException.notOwner("attempt");
        }
        if (!attempt.status().isFinalized()) {
            throw new BusinessException("This attempt has not been submitted yet.");
        }
        return build(attempt);
    }

    @Transactional(readOnly = true)
    public ResultResponse forTeacher(long attemptId, long teacherId) {
        ExamAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> ResourceNotFoundException.of("Attempt", attemptId));
        Quiz quiz = quizRepository.findById(attempt.quizId())
                .orElseThrow(() -> ResourceNotFoundException.of("Examination", attempt.quizId()));
        if (quiz.teacherId() != teacherId) {
            throw UnauthorizedAccessException.notOwner("attempt");
        }
        if (!attempt.status().isFinalized()) {
            throw new BusinessException("This attempt is still in progress.");
        }
        return build(attempt);
    }

    @Transactional(readOnly = true)
    public ResultResponse build(long attempt) {
        return buildForAttempt(attempt);
    }

    /**
     * Shared assembly used by the grading engine and the two read paths above.
     */
    @Transactional(readOnly = true)
    public ResultResponse buildForAttempt(long attemptId) {
        ExamAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> ResourceNotFoundException.of("Attempt", attemptId));
        return build(attempt);
    }

    private ResultResponse build(ExamAttempt attempt) {
        Quiz quiz = quizRepository.findById(attempt.quizId())
                .orElseThrow(() -> ResourceNotFoundException.of("Examination", attempt.quizId()));
        User student = userRepository.findById(attempt.studentId())
                .orElseThrow(() -> ResourceNotFoundException.of("Account", attempt.studentId()));

        List<Question> questions = questionRepository.findByQuizId(attempt.quizId());
        List<AnswerOption> options = answerOptionRepository.findByQuizId(attempt.quizId());
        Map<Long, List<AnswerOption>> optionsByQuestion = options.stream()
                .collect(Collectors.groupingBy(AnswerOption::questionId));
        Map<Long, AttemptAnswer> answersByQuestion = attemptAnswerRepository.findByAttempt(attempt.id()).stream()
                .collect(Collectors.toMap(AttemptAnswer::questionId, Function.identity(), (a, b) -> a));

        List<ResultResponse.ResultQuestion> rows = new ArrayList<>();
        int correctCount = 0;
        int incorrectCount = 0;
        int unansweredCount = 0;

        for (Question question : questions) {
            List<AnswerOption> questionOptions = optionsByQuestion.getOrDefault(question.id(), List.of());
            AttemptAnswer answer = answersByQuestion.get(question.id());
            AnswerOption selected = answer == null || answer.selectedOptionId() == null
                    ? null
                    : questionOptions.stream()
                        .filter(option -> option.id() == answer.selectedOptionId())
                        .findFirst().orElse(null);
            AnswerOption correct = questionOptions.stream()
                    .filter(AnswerOption::correct).findFirst().orElse(null);

            boolean answered = selected != null;
            boolean isCorrect = answered && correct != null && correct.id() == selected.id();
            BigDecimal awarded = answer == null || answer.awardedPoints() == null
                    ? BigDecimal.ZERO : answer.awardedPoints();

            if (!answered) {
                unansweredCount++;
            } else if (isCorrect) {
                correctCount++;
            } else {
                incorrectCount++;
            }

            rows.add(new ResultResponse.ResultQuestion(
                    question.id(),
                    question.position(),
                    question.questionText(),
                    question.points(),
                    answered,
                    isCorrect,
                    awarded,
                    selected == null ? "Not answered" : selected.letter() + ". " + selected.optionText(),
                    correct == null ? "No correct option" : correct.letter() + ". " + correct.optionText()
            ));
        }

        BigDecimal maxScore = attempt.maxScore() != null ? attempt.maxScore() : BigDecimal.ZERO;
        BigDecimal score = attempt.score() != null ? attempt.score() : BigDecimal.ZERO;
        BigDecimal percentage = percentage(score, maxScore);
        BigDecimal passPercentage = appProperties.grading().passPercentage();

        return new ResultResponse(
                attempt.id(),
                quiz.id(),
                quiz.title(),
                quiz.teacherName(),
                student.fullName(),
                attempt.status(),
                attempt.attemptNumber(),
                attempt.startedAt(),
                attempt.submittedAt(),
                score,
                maxScore,
                percentage,
                passPercentage,
                percentage.compareTo(passPercentage) >= 0,
                correctCount,
                incorrectCount,
                unansweredCount,
                questions.size(),
                rows
        );
    }

    public static BigDecimal percentage(BigDecimal score, BigDecimal maxScore) {
        if (maxScore == null || maxScore.signum() == 0) {
            return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
        }
        return score.multiply(BigDecimal.valueOf(100))
                .divide(maxScore, 1, RoundingMode.HALF_UP);
    }

    public AttemptStatus statusOf(long attemptId) {
        return attemptRepository.findById(attemptId)
                .map(ExamAttempt::status)
                .orElseThrow(() -> ResourceNotFoundException.of("Attempt", attemptId));
    }
}
