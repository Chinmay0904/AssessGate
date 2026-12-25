package com.assessify.service;

import com.assessify.dto.QuestionRequest;
import com.assessify.enums.QuizStatus;
import com.assessify.exception.BusinessException;
import com.assessify.exception.UnauthorizedAccessException;
import com.assessify.model.AnswerOption;
import com.assessify.model.Question;
import com.assessify.model.Quiz;
import com.assessify.repository.AnswerOptionRepository;
import com.assessify.repository.AttemptAnswerRepository;
import com.assessify.repository.QuestionRepository;
import com.assessify.repository.QuizRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Question management")
class QuestionServiceTest {

    @Mock
    private QuizRepository quizRepository;
    @Mock
    private QuestionRepository questionRepository;
    @Mock
    private AnswerOptionRepository answerOptionRepository;
    @Mock
    private AttemptAnswerRepository attemptAnswerRepository;

    private QuestionService questionService;

    @BeforeEach
    void setUp() {
        questionService = new QuestionService(quizRepository, questionRepository, answerOptionRepository,
                attemptAnswerRepository);
    }

    private static Quiz quiz(long id, long teacherId, QuizStatus status) {
        return new Quiz(id, teacherId, "Teacher", "Quiz title", "Description", 20, 2, status,
                OffsetDateTime.now(), OffsetDateTime.now(), null);
    }

    private static AnswerOption option(long id, long questionId, int position, boolean correct) {
        return new AnswerOption(id, questionId, "Option " + position, position, correct);
    }

    private static Question question(long id, long quizId, int position, List<AnswerOption> options) {
        return new Question(id, quizId, "A valid question text", position, new BigDecimal("2.00"),
                OffsetDateTime.now(), options);
    }

    private static QuestionRequest request() {
        QuestionRequest request = new QuestionRequest();
        request.setQuestionText("What is the capital city of France?");
        request.setPoints(new BigDecimal("2.00"));
        request.setOption1("Paris");
        request.setOption2("Lyon");
        request.setOption3("Marseille");
        request.setOption4("Nice");
        request.setCorrectOption(1);
        return request;
    }

    @Test
    @DisplayName("a draft with four options and one correct answer has no problems")
    void validQuizHasNoProblems() {
        List<AnswerOption> options = List.of(
                option(1, 100, 1, true), option(2, 100, 2, false),
                option(3, 100, 3, false), option(4, 100, 4, false));
        Question worthTenMarks = new Question(100, 1, "A valid question text", 1, new BigDecimal("10.00"),
                OffsetDateTime.now(), List.of());
        when(questionRepository.findByQuizId(1L)).thenReturn(List.of(worthTenMarks));
        when(answerOptionRepository.findByQuestionIds(List.of(100L))).thenReturn(options);

        assertThat(questionService.validationProblems(1L)).isEmpty();
    }

    @Test
    @DisplayName("an examination without questions cannot be published")
    void emptyQuizReportsMissingQuestions() {
        when(questionRepository.findByQuizId(1L)).thenReturn(List.of());

        assertThat(questionService.validationProblems(1L))
                .containsExactly("Add at least one question.");
    }

    @Test
    @DisplayName("a question with only three options is reported")
    void threeOptionsAreRejected() {
        List<AnswerOption> options = List.of(
                option(1, 100, 1, true), option(2, 100, 2, false), option(3, 100, 3, false));
        when(questionRepository.findByQuizId(1L)).thenReturn(List.of(question(100, 1, 1, List.of())));
        when(answerOptionRepository.findByQuestionIds(List.of(100L))).thenReturn(options);

        assertThat(questionService.validationProblems(1L))
                .anyMatch(problem -> problem.contains("exactly four non-empty options"));
    }

    @Test
    @DisplayName("a question without a correct option is reported")
    void missingCorrectOptionIsReported() {
        List<AnswerOption> options = List.of(
                option(1, 100, 1, false), option(2, 100, 2, false),
                option(3, 100, 3, false), option(4, 100, 4, false));
        when(questionRepository.findByQuizId(1L)).thenReturn(List.of(question(100, 1, 1, List.of())));
        when(answerOptionRepository.findByQuestionIds(List.of(100L))).thenReturn(options);

        assertThat(questionService.validationProblems(1L))
                .anyMatch(problem -> problem.contains("exactly one correct option"));
    }

    @Test
    @DisplayName("the validator flags any question that does not have exactly one correct answer")
    void moreThanOneCorrectOptionIsReported() {
        List<AnswerOption> options = List.of(
                option(1, 100, 1, true), option(2, 100, 2, true),
                option(3, 100, 3, false), option(4, 100, 4, false));
        when(questionRepository.findByQuizId(1L)).thenReturn(List.of(question(100, 1, 1, List.of())));
        when(answerOptionRepository.findByQuestionIds(List.of(100L))).thenReturn(options);

        assertThat(questionService.validationProblems(1L))
                .anyMatch(problem -> problem.contains("exactly one correct option"));
    }

    @Test
    @DisplayName("questions cannot be added to a published examination")
    void cannotAddQuestionToPublishedQuiz() {
        when(quizRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(quiz(1L, 5L, QuizStatus.PUBLISHED)));

        assertThatThrownBy(() -> questionService.addQuestion(5L, 1L, request()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("draft");
        verify(questionRepository, never()).insert(anyLong(), any(), anyInt(), any());
    }

    @Test
    @DisplayName("a teacher cannot add questions to another teacher's examination")
    void cannotAddQuestionToForeignQuiz() {
        when(quizRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(quiz(1L, 99L, QuizStatus.DRAFT)));

        assertThatThrownBy(() -> questionService.addQuestion(5L, 1L, request()))
                .isInstanceOf(UnauthorizedAccessException.class);
    }

    @Test
    @DisplayName("adding a question stores four options with exactly one correct answer")
    void addQuestionStoresFourOptions() {
        when(quizRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(quiz(1L, 5L, QuizStatus.DRAFT)));
        when(questionRepository.nextPosition(1L)).thenReturn(2);
        when(questionRepository.insert(anyLong(), any(), anyInt(), any())).thenReturn(77L);

        long id = questionService.addQuestion(5L, 1L, request());

        assertThat(id).isEqualTo(77L);
        verify(answerOptionRepository).insert(77L, "Paris", 1, true);
        verify(answerOptionRepository).insert(77L, "Lyon", 2, false);
        verify(answerOptionRepository).insert(77L, "Marseille", 3, false);
        verify(answerOptionRepository).insert(77L, "Nice", 4, false);
    }

    @Test
    @DisplayName("updating a question clears then rewrites the correct flag")
    void updateQuestionRewritesOptions() {
        when(quizRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(quiz(1L, 5L, QuizStatus.DRAFT)));
        when(questionRepository.findByIdAndQuiz(10L, 1L)).thenReturn(Optional.of(question(10L, 1L, 1, List.of())));

        questionService.updateQuestion(5L, 1L, 10L, request());

        verify(answerOptionRepository).clearCorrectFlags(10L);
        verify(answerOptionRepository).upsert(10L, "Marseille", 3, false);
        verify(questionRepository).update(10L, "What is the capital city of France?", new BigDecimal("2.00"));
    }

    @Test
    @DisplayName("a question that already has student answers cannot be deleted")
    void cannotDeleteAnsweredQuestion() {
        when(quizRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(quiz(1L, 5L, QuizStatus.DRAFT)));
        when(questionRepository.findByIdAndQuiz(10L, 1L)).thenReturn(Optional.of(question(10L, 1L, 1, List.of())));
        when(attemptAnswerRepository.countReferencesToQuestion(10L)).thenReturn(3);

        assertThatThrownBy(() -> questionService.deleteQuestion(5L, 1L, 10L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("student answers");
        verify(questionRepository, never()).delete(anyLong());
    }

    @Test
    @DisplayName("moving a question renumbers positions inside a transaction")
    void moveQuestionReordersPositions() {
        when(quizRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(quiz(1L, 5L, QuizStatus.DRAFT)));
        when(questionRepository.orderedIds(1L)).thenReturn(List.of(10L, 11L, 12L));

        questionService.moveQuestion(5L, 1L, 12L, -1);

        verify(questionRepository).shiftPositionsOutOfRange(1L);
        verify(questionRepository).setPosition(10L, 1);
        verify(questionRepository).setPosition(12L, 2);
        verify(questionRepository).setPosition(11L, 3);
    }
}
