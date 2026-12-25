package com.assessify.service;

import com.assessify.dto.AnswerSaveResponse;
import com.assessify.dto.ExamView;
import com.assessify.dto.ResultResponse;
import com.assessify.enums.AttemptStatus;
import com.assessify.enums.QuizStatus;
import com.assessify.exception.BusinessException;
import com.assessify.exception.ResourceNotFoundException;
import com.assessify.exception.UnauthorizedAccessException;
import com.assessify.model.AnswerOption;
import com.assessify.model.AttemptAnswer;
import com.assessify.model.ExamAttempt;
import com.assessify.model.Question;
import com.assessify.model.Quiz;
import com.assessify.repository.AnswerOptionRepository;
import com.assessify.repository.AttemptAnswerRepository;
import com.assessify.repository.AttemptRepository;
import com.assessify.repository.QuestionRepository;
import com.assessify.repository.QuizRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Starts, resumes, saves and finalizes attempts.
 *
 * <p>The server clock and the stored {@code expires_at} are the only source of truth for time. Starting an
 * attempt locks the quiz row, which serializes concurrent start clicks, and a partial unique index makes a
 * second simultaneous active attempt impossible.</p>
 */
@Service
public class AttemptService {

    private static final Logger log = LoggerFactory.getLogger(AttemptService.class);

    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final AnswerOptionRepository answerOptionRepository;
    private final AttemptRepository attemptRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final GradingService gradingService;

    public AttemptService(QuizRepository quizRepository,
                          QuestionRepository questionRepository,
                          AnswerOptionRepository answerOptionRepository,
                          AttemptRepository attemptRepository,
                          AttemptAnswerRepository attemptAnswerRepository,
                          GradingService gradingService) {
        this.quizRepository = quizRepository;
        this.questionRepository = questionRepository;
        this.answerOptionRepository = answerOptionRepository;
        this.attemptRepository = attemptRepository;
        this.attemptAnswerRepository = attemptAnswerRepository;
        this.gradingService = gradingService;
    }

    /**
     * Starts an attempt, or resumes the one already running for this student and quiz.
     */
    @Transactional
    public long startOrResume(long studentId, long quizId) {
        Quiz quiz = quizRepository.findByIdForUpdate(quizId)
                .orElseThrow(() -> ResourceNotFoundException.of("Examination", quizId));

        if (quiz.status() != QuizStatus.PUBLISHED) {
            throw new BusinessException("This examination is not open for attempts.");
        }
        int questionCount = questionRepository.countByQuiz(quizId);
        if (questionCount == 0) {
            throw new BusinessException("This examination has no questions yet.");
        }

        var active = attemptRepository.findActive(quizId, studentId);
        if (active.isPresent()) {
            return active.get().id();
        }

        int used = attemptRepository.countByQuizAndStudent(quizId, studentId);
        if (used >= quiz.maxAttempts()) {
            throw new BusinessException("You have used all " + quiz.maxAttempts() + " attempts for this examination.");
        }

        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime expiresAt = now.plusMinutes(quiz.durationMinutes());
        long attemptId = attemptRepository.insert(quizId, studentId, used + 1, now, expiresAt);
        log.info("Student {} started attempt {} of quiz {}", studentId, attemptId, quizId);
        return attemptId;
    }

    @Transactional(readOnly = true)
    public ExamAttempt requireOwned(long attemptId, long studentId) {
        ExamAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> ResourceNotFoundException.of("Attempt", attemptId));
        if (attempt.studentId() != studentId) {
            throw UnauthorizedAccessException.notOwner("attempt");
        }
        return attempt;
    }

    /**
     * Finalizes an overdue attempt exactly once. Returns true when grading ran now.
     */
    @Transactional
    public boolean expireIfDue(long attemptId) {
        ExamAttempt attempt = attemptRepository.findByIdForUpdate(attemptId)
                .orElseThrow(() -> ResourceNotFoundException.of("Attempt", attemptId));
        if (attempt.status().isFinalized() || !attempt.isExpired(OffsetDateTime.now())) {
            return false;
        }
        gradingService.grade(attemptId, AttemptStatus.EXPIRED);
        return true;
    }

    /**
     * Background sweep for attempts nobody came back to.
     */
    public int expireDueAttempts(int limit) {
        List<Long> due = attemptRepository.findExpiredIds(OffsetDateTime.now(), limit);
        int graded = 0;
        for (Long attemptId : due) {
            try {
                if (gradingService.grade(attemptId, AttemptStatus.EXPIRED).newlyFinalized()) {
                    graded++;
                }
            } catch (RuntimeException ex) {
                log.warn("Could not expire attempt {} ({})", attemptId, ex.getClass().getSimpleName());
            }
        }
        return graded;
    }

    @Transactional(readOnly = true)
    public ExamView buildExamView(ExamAttempt attempt) {
        Quiz quiz = quizRepository.findById(attempt.quizId())
                .orElseThrow(() -> ResourceNotFoundException.of("Examination", attempt.quizId()));
        List<Question> questions = questionRepository.findByQuizId(attempt.quizId());
        Map<Long, List<AnswerOption>> optionsByQuestion = answerOptionRepository.findByQuizId(attempt.quizId())
                .stream().collect(Collectors.groupingBy(AnswerOption::questionId));

        List<ExamView.ExamQuestion> examQuestions = new ArrayList<>();
        for (Question question : questions) {
            List<ExamView.OptionView> options = optionsByQuestion.getOrDefault(question.id(), List.of()).stream()
                    .map(option -> new ExamView.OptionView(option.id(), option.position(), option.optionText()))
                    .toList();
            examQuestions.add(new ExamView.ExamQuestion(
                    question.id(), question.position(), question.questionText(), question.points(), options));
        }

        Map<Long, Long> savedAnswers = new LinkedHashMap<>();
        Map<Long, Long> revisions = new LinkedHashMap<>();
        for (AttemptAnswer answer : attemptAnswerRepository.findByAttempt(attempt.id())) {
            revisions.put(answer.questionId(), answer.revision());
            if (answer.selectedOptionId() != null) {
                savedAnswers.put(answer.questionId(), answer.selectedOptionId());
            }
        }

        return new ExamView(
                attempt,
                quiz,
                examQuestions,
                savedAnswers,
                revisions,
                attempt.remainingSeconds(OffsetDateTime.now()),
                savedAnswers.size(),
                questionRepository.totalPoints(attempt.quizId()));
    }

    /**
     * Stores one selection. Only the option id is accepted; correctness and marks are decided later
     * by the grading engine.
     */
    @Transactional
    public AnswerSaveResponse saveAnswer(long attemptId, long studentId, long questionId, Long optionId,
                                         long revision) {
        ExamAttempt attempt = attemptRepository.findByIdForUpdate(attemptId)
                .orElseThrow(() -> ResourceNotFoundException.of("Attempt", attemptId));

        if (attempt.studentId() != studentId) {
            throw UnauthorizedAccessException.notOwner("attempt");
        }
        if (attempt.status().isFinalized()) {
            throw new BusinessException("This attempt has already been submitted.");
        }
        if (attempt.isExpired(OffsetDateTime.now())) {
            gradingService.grade(attemptId, AttemptStatus.EXPIRED);
            return new AnswerSaveResponse(
                    attemptAnswerRepository.countAnswered(attemptId),
                    questionRepository.countByQuiz(attempt.quizId()),
                    0,
                    AttemptStatus.EXPIRED.name());
        }

        Question question = questionRepository.findByIdAndQuiz(questionId, attempt.quizId())
                .orElseThrow(() -> new BusinessException("That question does not belong to this examination."));

        if (optionId != null) {
            AnswerOption option = answerOptionRepository.findById(optionId)
                    .orElseThrow(() -> new BusinessException("That answer option does not exist."));
            if (option.questionId() != question.id()) {
                throw new BusinessException("That answer option does not belong to this question.");
            }
        }

        // The attempt lock also serializes this check with grading and writes from other tabs.
        var previous = attemptAnswerRepository.find(attemptId, questionId);
        long current = previous.map(AttemptAnswer::revision).orElse(0L);
        if (revision == current) {
            attemptAnswerRepository.saveSelection(attemptId, question.id(), optionId);
        } else if (revision != current - 1 || previous.isEmpty()
                || !java.util.Objects.equals(previous.get().selectedOptionId(), optionId)) {
            // A retry after a lost acknowledgement is safe only for the very same write.
            throw new BusinessException("Answer changed elsewhere. Reload to review the saved answer.");
        }

        return new AnswerSaveResponse(
                attemptAnswerRepository.countAnswered(attemptId),
                questionRepository.countByQuiz(attempt.quizId()),
                attempt.remainingSeconds(OffsetDateTime.now()),
                attempt.status().name());
    }

    @Transactional(readOnly = true)
    public int answeredCount(long attemptId) {
        return attemptAnswerRepository.countAnswered(attemptId);
    }

    @Transactional(readOnly = true)
    public int totalQuestions(long quizId) {
        return questionRepository.countByQuiz(quizId);
    }

    @Transactional(readOnly = true)
    public BigDecimal totalMarks(long quizId) {
        return questionRepository.totalPoints(quizId);
    }

    /**
     * Manual submission. Idempotent: a repeated request returns the stored result untouched.
     */
    @Transactional
    public ResultResponse submit(long attemptId, long studentId) {
        ExamAttempt attempt = attemptRepository.findByIdForUpdate(attemptId)
                .orElseThrow(() -> ResourceNotFoundException.of("Attempt", attemptId));

        if (attempt.studentId() != studentId) {
            throw UnauthorizedAccessException.notOwner("attempt");
        }
        if (attempt.status().isFinalized()) {
            return gradingService.gradeAndBuildResult(attemptId, attempt.status());
        }

        AttemptStatus target = attempt.isExpired(OffsetDateTime.now())
                ? AttemptStatus.EXPIRED
                : AttemptStatus.SUBMITTED;
        return gradingService.gradeAndBuildResult(attemptId, target);
    }

    /**
     * Resumes an in-progress attempt when a student returns to a quiz they already started.
     */
    @Transactional(readOnly = true)
    public java.util.Optional<Long> activeAttemptId(long quizId, long studentId) {
        return attemptRepository.findActive(quizId, studentId).map(ExamAttempt::id);
    }
}
