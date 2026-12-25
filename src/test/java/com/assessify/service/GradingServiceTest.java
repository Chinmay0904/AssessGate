package com.assessify.service;

import com.assessify.enums.AttemptStatus;
import com.assessify.model.AttemptAnswer;
import com.assessify.model.ExamAttempt;
import com.assessify.model.Question;
import com.assessify.repository.AnswerOptionRepository;
import com.assessify.repository.AttemptAnswerRepository;
import com.assessify.repository.AttemptRepository;
import com.assessify.repository.QuestionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Grading engine")
class GradingServiceTest {

    @Mock
    private AttemptRepository attemptRepository;
    @Mock
    private AttemptAnswerRepository attemptAnswerRepository;
    @Mock
    private QuestionRepository questionRepository;
    @Mock
    private AnswerOptionRepository answerOptionRepository;
    @Mock
    private ResultService resultService;

    private GradingService gradingService;

    @BeforeEach
    void setUp() {
        gradingService = new GradingService(attemptRepository, attemptAnswerRepository,
                questionRepository, answerOptionRepository, resultService);
    }

    private static Question question(long id, int position, String points) {
        return new Question(id, 10L, "Question " + position + " text", position, new BigDecimal(points),
                OffsetDateTime.now(), List.of());
    }

    private static AttemptAnswer answer(long questionId, Long optionId) {
        return new AttemptAnswer(questionId, 1L, questionId, optionId, null, BigDecimal.ZERO, OffsetDateTime.now(), 0);
    }

    private static ExamAttempt attempt(AttemptStatus status, BigDecimal score, BigDecimal maxScore) {
        OffsetDateTime now = OffsetDateTime.now();
        return new ExamAttempt(1L, 10L, 5L, 1, status, now.minusMinutes(10), now.plusMinutes(10),
                status == AttemptStatus.IN_PROGRESS ? null : now, score, maxScore);
    }

    @Test
    @DisplayName("awards marks only for correct selections and totals weighted questions")
    void gradesWeightedQuestions() {
        when(attemptRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(attempt(AttemptStatus.IN_PROGRESS, null, null)));
        when(questionRepository.findByQuizId(10L)).thenReturn(List.of(
                question(101, 1, "2.00"), question(102, 2, "2.00"),
                question(103, 3, "3.00"), question(104, 4, "3.00")));
        when(answerOptionRepository.correctOptionIdsByQuiz(10L))
                .thenReturn(Map.of(101L, 1001L, 102L, 1003L, 103L, 1005L, 104L, 1007L));
        when(attemptAnswerRepository.findByAttempt(1L)).thenReturn(List.of(
                answer(101, 1001L),   // correct  -> 2
                answer(102, 1004L),   // wrong    -> 0
                answer(103, 1005L),   // correct  -> 3
                answer(104, null)));  // unanswered -> 0
        when(attemptRepository.finalizeAttempt(eq(1L), eq(AttemptStatus.SUBMITTED), any(), any(), any()))
                .thenReturn(1);

        GradingService.GradingOutcome outcome = gradingService.grade(1L, AttemptStatus.SUBMITTED);

        assertThat(outcome.score()).isEqualByComparingTo("5.00");
        assertThat(outcome.maxScore()).isEqualByComparingTo("10.00");
        assertThat(outcome.newlyFinalized()).isTrue();
        assertThat(outcome.status()).isEqualTo(AttemptStatus.SUBMITTED);
    }

    @Test
    @DisplayName("stores a zero mark verdict for unanswered questions")
    void unansweredQuestionsScoreZero() {
        when(attemptRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(attempt(AttemptStatus.IN_PROGRESS, null, null)));
        when(questionRepository.findByQuizId(10L)).thenReturn(List.of(question(101, 1, "4.00")));
        when(answerOptionRepository.correctOptionIdsByQuiz(10L)).thenReturn(Map.of(101L, 1001L));
        when(attemptAnswerRepository.findByAttempt(1L)).thenReturn(List.of());
        when(attemptRepository.finalizeAttempt(eq(1L), eq(AttemptStatus.SUBMITTED), any(), any(), any())).thenReturn(1);

        GradingService.GradingOutcome outcome = gradingService.grade(1L, AttemptStatus.SUBMITTED);

        assertThat(outcome.score()).isEqualByComparingTo("0.00");
        assertThat(outcome.maxScore()).isEqualByComparingTo("4.00");
        verify(attemptAnswerRepository).saveGrading(1L, 101L, null, false, BigDecimal.ZERO);
    }

    @Test
    @DisplayName("a fully correct attempt earns every mark")
    void fullyCorrectAttempt() {
        when(attemptRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(attempt(AttemptStatus.IN_PROGRESS, null, null)));
        when(questionRepository.findByQuizId(10L)).thenReturn(List.of(
                question(101, 1, "2.50"), question(102, 2, "2.50")));
        when(answerOptionRepository.correctOptionIdsByQuiz(10L)).thenReturn(Map.of(101L, 11L, 102L, 22L));
        when(attemptAnswerRepository.findByAttempt(1L)).thenReturn(List.of(
                answer(101, 11L), answer(102, 22L)));
        when(attemptRepository.finalizeAttempt(eq(1L), eq(AttemptStatus.SUBMITTED), any(), any(), any())).thenReturn(1);

        GradingService.GradingOutcome outcome = gradingService.grade(1L, AttemptStatus.SUBMITTED);

        assertThat(outcome.score()).isEqualByComparingTo("5.00");
        assertThat(outcome.maxScore()).isEqualByComparingTo("5.00");
        verify(attemptAnswerRepository, times(2)).saveGrading(eq(1L), anyLong(), anyLong(), eq(true), any());
    }

    @Test
    @DisplayName("never regrades an attempt that is already finalized")
    void alreadyFinalizedAttemptIsUntouched() {
        when(attemptRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(attempt(AttemptStatus.SUBMITTED, new BigDecimal("7.00"), new BigDecimal("10.00"))));

        GradingService.GradingOutcome outcome = gradingService.grade(1L, AttemptStatus.SUBMITTED);

        assertThat(outcome.newlyFinalized()).isFalse();
        assertThat(outcome.score()).isEqualByComparingTo("7.00");
        verifyNoInteractions(questionRepository, answerOptionRepository, attemptAnswerRepository);
        verify(attemptRepository, never()).finalizeAttempt(anyLong(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("returns the stored score when another request finalized first")
    void concurrentFinalizationKeepsStoredScore() {
        when(attemptRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(attempt(AttemptStatus.IN_PROGRESS, null, null)));
        when(questionRepository.findByQuizId(10L)).thenReturn(List.of(question(101, 1, "2.00")));
        when(answerOptionRepository.correctOptionIdsByQuiz(10L)).thenReturn(Map.of(101L, 1001L));
        when(attemptAnswerRepository.findByAttempt(1L)).thenReturn(List.of(answer(101, 1001L)));
        when(attemptRepository.finalizeAttempt(eq(1L), eq(AttemptStatus.SUBMITTED), any(), any(), any())).thenReturn(0);
        when(attemptRepository.findById(1L))
                .thenReturn(Optional.of(attempt(AttemptStatus.SUBMITTED, new BigDecimal("1.00"), new BigDecimal("2.00"))));

        GradingService.GradingOutcome outcome = gradingService.grade(1L, AttemptStatus.SUBMITTED);

        assertThat(outcome.newlyFinalized()).isFalse();
        assertThat(outcome.score()).isEqualByComparingTo("1.00");
    }

    @Test
    @DisplayName("a neutral target status is stored as SUBMITTED")
    void neutralTargetBecomesSubmitted() {
        when(attemptRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(attempt(AttemptStatus.IN_PROGRESS, null, null)));
        when(questionRepository.findByQuizId(10L)).thenReturn(List.of(question(101, 1, "2.00")));
        when(answerOptionRepository.correctOptionIdsByQuiz(10L)).thenReturn(Map.of(101L, 1001L));
        when(attemptAnswerRepository.findByAttempt(1L)).thenReturn(List.of(answer(101, 1001L)));
        when(attemptRepository.finalizeAttempt(eq(1L), eq(AttemptStatus.SUBMITTED), any(), any(), any())).thenReturn(1);

        GradingService.GradingOutcome outcome = gradingService.grade(1L, AttemptStatus.IN_PROGRESS);

        assertThat(outcome.status()).isEqualTo(AttemptStatus.SUBMITTED);
    }

    @Test
    @DisplayName("an expired attempt is finalized with the EXPIRED status")
    void expiredAttemptIsMarkedExpired() {
        when(attemptRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(attempt(AttemptStatus.IN_PROGRESS, null, null)));
        when(questionRepository.findByQuizId(10L)).thenReturn(List.of(question(101, 1, "3.00")));
        when(answerOptionRepository.correctOptionIdsByQuiz(10L)).thenReturn(Map.of(101L, 1001L));
        when(attemptAnswerRepository.findByAttempt(1L)).thenReturn(List.of(answer(101, 1001L)));
        when(attemptRepository.finalizeAttempt(eq(1L), eq(AttemptStatus.EXPIRED), any(), any(), any())).thenReturn(1);

        GradingService.GradingOutcome outcome = gradingService.grade(1L, AttemptStatus.EXPIRED);

        assertThat(outcome.status()).isEqualTo(AttemptStatus.EXPIRED);
        assertThat(outcome.score()).isEqualByComparingTo("3.00");
        verify(attemptAnswerRepository).saveGrading(eq(1L), eq(101L), eq(1001L), eq(true), any());
    }
}
