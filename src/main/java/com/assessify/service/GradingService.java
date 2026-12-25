package com.assessify.service;

import com.assessify.dto.ResultResponse;
import com.assessify.enums.AttemptStatus;
import com.assessify.exception.ResourceNotFoundException;
import com.assessify.model.AttemptAnswer;
import com.assessify.model.ExamAttempt;
import com.assessify.model.Question;
import com.assessify.repository.AttemptAnswerRepository;
import com.assessify.repository.AttemptRepository;
import com.assessify.repository.AnswerOptionRepository;
import com.assessify.repository.QuestionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The only place a score is ever produced.
 *
 * <p>Correctness is decided by comparing the stored selection with the correct option row in PostgreSQL.
 * Scores, marks and flags from the browser are never read. The attempt row is locked for the duration of
 * the transaction and the final update only succeeds while the attempt is still IN_PROGRESS, which makes
 * grading idempotent under concurrent submissions.</p>
 */
@Service
public class GradingService {

    private static final Logger log = LoggerFactory.getLogger(GradingService.class);

    private final AttemptRepository attemptRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final ResultService resultService;

    public GradingService(AttemptRepository attemptRepository,
                          AttemptAnswerRepository attemptAnswerRepository,
                          QuestionRepository questionRepository,
                          AnswerOptionRepository answerOptionRepository,
                          ResultService resultService) {
        this.attemptRepository = attemptRepository;
        this.attemptAnswerRepository = attemptAnswerRepository;
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
        this.resultService = resultService;
    }

    /**
     * Grades and finalizes an attempt. Calling it twice returns the already stored result unchanged.
     */
    @Transactional
    public GradingOutcome grade(long attemptId, AttemptStatus targetStatus) {
        AttemptStatus status = targetStatus == AttemptStatus.IN_PROGRESS ? AttemptStatus.SUBMITTED : targetStatus;

        ExamAttempt attempt = attemptRepository.findByIdForUpdate(attemptId)
                .orElseThrow(() -> ResourceNotFoundException.of("Attempt", attemptId));

        if (attempt.status().isFinalized()) {
            return new GradingOutcome(attempt.id(), attempt.status(), attempt.score(), attempt.maxScore(), false);
        }

        List<Question> questions = questionRepository.findByQuizId(attempt.quizId());
        Map<Long, Long> correctOptionByQuestion = answerOptionRepository.correctOptionIdsByQuiz(attempt.quizId());
        Map<Long, AttemptAnswer> answers = attemptAnswerRepository.findByAttempt(attempt.id()).stream()
                .collect(Collectors.toMap(AttemptAnswer::questionId, Function.identity(), (a, b) -> a));

        BigDecimal awardedTotal = BigDecimal.ZERO;
        BigDecimal maxTotal = BigDecimal.ZERO;

        for (Question question : questions) {
            AttemptAnswer answer = answers.get(question.id());
            Long selected = answer == null ? null : answer.selectedOptionId();
            Long correct = correctOptionByQuestion.get(question.id());

            boolean isCorrect = selected != null && Objects.equals(selected, correct);
            BigDecimal awarded = isCorrect ? question.points() : BigDecimal.ZERO;

            awardedTotal = awardedTotal.add(awarded);
            maxTotal = maxTotal.add(question.points());

            attemptAnswerRepository.saveGrading(attempt.id(), question.id(), selected, isCorrect, awarded);
        }

        int updated = attemptRepository.finalizeAttempt(
                attempt.id(), status, status == AttemptStatus.EXPIRED ? attempt.expiresAt() : OffsetDateTime.now(),
                awardedTotal, maxTotal);

        if (updated == 0) {
            // Another transaction finalized first: return what is stored, never recompute on top of it.
            ExamAttempt fresh = attemptRepository.findById(attempt.id())
                    .orElseThrow(() -> ResourceNotFoundException.of("Attempt", attempt.id()));
            return new GradingOutcome(fresh.id(), fresh.status(), fresh.score(), fresh.maxScore(), false);
        }

        log.info("Attempt {} finalized as {}", attempt.id(), status);
        return new GradingOutcome(attempt.id(), status, awardedTotal, maxTotal, true);
    }

    @Transactional
    public ResultResponse gradeAndBuildResult(long attemptId, AttemptStatus targetStatus) {
        grade(attemptId, targetStatus);
        return resultService.buildForAttempt(attemptId);
    }

    public record GradingOutcome(long attemptId, AttemptStatus status, BigDecimal score,
                                 BigDecimal maxScore, boolean newlyFinalized) {
    }
}
