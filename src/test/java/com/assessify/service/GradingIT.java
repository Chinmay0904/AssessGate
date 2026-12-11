package com.assessify.service;

import com.assessify.dto.ResultResponse;
import com.assessify.enums.AttemptStatus;
import com.assessify.model.ExamAttempt;
import com.assessify.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Automated grading")
class GradingIT extends IntegrationTestBase {

    @org.springframework.beans.factory.annotation.Autowired
    private ResultService resultService;

    /**
     * Four questions worth 2, 2, 3 and 3 marks; the student answers A (correct), B (wrong), D (correct)
     * and leaves the last one blank.
     */
    private long gradedAttempt() {
        long quizId = newQuiz(teacher.id(), "Weighted grading quiz", 40, 2);
        long q1 = addQuestion(quizId, 1, "Question one text", "2.00", 1);
        long q2 = addQuestion(quizId, 2, "Question two text", "2.00", 3);
        long q3 = addQuestion(quizId, 3, "Question three text", "3.00", 4);
        addQuestion(quizId, 4, "Question four text", "3.00", 2);
        publish(quizId);

        long attemptId = attemptRepository.insert(quizId, student.id(), 1,
                OffsetDateTime.now().minusMinutes(5), OffsetDateTime.now().plusMinutes(35));
        attemptAnswerRepository.saveSelection(attemptId, q1, optionId(q1, 1));
        attemptAnswerRepository.saveSelection(attemptId, q2, optionId(q2, 2));
        attemptAnswerRepository.saveSelection(attemptId, q3, optionId(q3, 4));
        return attemptId;
    }

    @Test
    @DisplayName("grading follows the documented weighted example: 5 out of 10")
    void gradedWeightedExample() {
        long attemptId = gradedAttempt();

        GradingService.GradingOutcome outcome = gradingService.grade(attemptId, AttemptStatus.SUBMITTED);

        assertThat(outcome.score()).isEqualByComparingTo("5.00");
        assertThat(outcome.maxScore()).isEqualByComparingTo("10.00");
        assertThat(outcome.status()).isEqualTo(AttemptStatus.SUBMITTED);

        ResultResponse result = resultService.forStudent(attemptId, student.id());
        assertThat(result.correctCount()).isEqualTo(2);
        assertThat(result.incorrectCount()).isEqualTo(1);
        assertThat(result.unansweredCount()).isEqualTo(1);
        assertThat(result.percentage()).isEqualByComparingTo("50.0");
        assertThat(result.passed()).isTrue();
    }

    @Test
    @DisplayName("an incorrect answer receives zero marks while a correct one receives full marks")
    void partialMarksAreAwardedPerQuestion() {
        long quizId = newQuiz(teacher.id(), "Per question quiz", 20, 1);
        long q1 = addQuestion(quizId, 1, "Correct answer question", "4.00", 2);
        long q2 = addQuestion(quizId, 2, "Wrong answer question", "6.00", 1);
        publish(quizId);
        long attemptId = attemptRepository.insert(quizId, student.id(), 1,
                OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(20));
        attemptAnswerRepository.saveSelection(attemptId, q1, optionId(q1, 2));
        attemptAnswerRepository.saveSelection(attemptId, q2, optionId(q2, 4));

        GradingService.GradingOutcome outcome = gradingService.grade(attemptId, AttemptStatus.SUBMITTED);

        assertThat(outcome.score()).isEqualByComparingTo("4.00");
        assertThat(outcome.maxScore()).isEqualByComparingTo("10.00");
    }

    @Test
    @DisplayName("a repeated submission never changes the finalized score")
    void repeatedSubmissionIsIdempotent() {
        long attemptId = gradedAttempt();
        GradingService.GradingOutcome first = gradingService.grade(attemptId, AttemptStatus.SUBMITTED);
        OffsetDateTime firstSubmittedAt = attemptRepository.findById(attemptId).orElseThrow().submittedAt();

        GradingService.GradingOutcome second = gradingService.grade(attemptId, AttemptStatus.SUBMITTED);
        GradingService.GradingOutcome third = gradingService.grade(attemptId, AttemptStatus.EXPIRED);

        assertThat(second.newlyFinalized()).isFalse();
        assertThat(third.newlyFinalized()).isFalse();
        assertThat(second.score()).isEqualByComparingTo(first.score());
        ExamAttempt stored = attemptRepository.findById(attemptId).orElseThrow();
        assertThat(stored.score()).isEqualByComparingTo("5.00");
        assertThat(stored.status()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(stored.submittedAt()).isEqualTo(firstSubmittedAt);
    }

    @Test
    @DisplayName("a repeated HTTP submission returns the same result without regrading")
    void repeatedHttpSubmissionKeepsScore() throws Exception {
        long attemptId = gradedAttempt();

        mockMvc.perform(post("/student/attempts/{id}/submit", attemptId).with(asStudent()).with(csrf()))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(post("/student/attempts/{id}/submit", attemptId).with(asStudent()).with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(attemptRepository.findById(attemptId).orElseThrow().score()).isEqualByComparingTo("5.00");
    }

    @Test
    @DisplayName("the background sweep grades attempts whose time has run out")
    void expiredAttemptsAreSwept() {
        long quizId = newQuiz(teacher.id(), "Sweep quiz", 20, 1);
        long question = addQuestion(quizId, 1, "Sweep question text", "2.00", 1);
        publish(quizId);
        long attemptId = attemptRepository.insert(quizId, student.id(), 1,
                OffsetDateTime.now().minusMinutes(30), OffsetDateTime.now().minusMinutes(5));
        attemptAnswerRepository.saveSelection(attemptId, question, optionId(question, 1));

        int graded = attemptService.expireDueAttempts(10);

        assertThat(graded).isGreaterThanOrEqualTo(1);
        ExamAttempt attempt = attemptRepository.findById(attemptId).orElseThrow();
        assertThat(attempt.status()).isEqualTo(AttemptStatus.EXPIRED);
        assertThat(attempt.score()).isEqualByComparingTo("2.00");
    }

    @Test
    @DisplayName("a result is not available while the attempt is still in progress")
    void resultHiddenBeforeSubmission() throws Exception {
        long quizId = newQuiz(teacher.id(), "In progress quiz", 20, 1);
        addQuestion(quizId, 1, "In progress question", "2.00", 1);
        publish(quizId);
        long attemptId = attemptRepository.insert(quizId, student.id(), 1,
                OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(20));

        mockMvc.perform(get("/student/attempts/{id}/result", attemptId).with(asStudent()))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("not been submitted")));
    }

    @Test
    @DisplayName("a submitted result page shows marks, percentage and answer details")
    void resultPageShowsEverything() throws Exception {
        long attemptId = gradedAttempt();

        mockMvc.perform(post("/student/attempts/{id}/submit", attemptId).with(asStudent()).with(csrf()))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/student/attempts/{id}/result", attemptId).with(asStudent()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("5.0")))
                .andExpect(content().string(containsString("50.0%")))
                .andExpect(content().string(containsString("Passed")));
    }

    @Test
    @DisplayName("the review page reveals the correct answers only after submission")
    void reviewRevealsAnswersAfterSubmission() throws Exception {
        long attemptId = gradedAttempt();
        attemptService.submit(attemptId, student.id());

        mockMvc.perform(get("/student/attempts/{id}/review", attemptId).with(asStudent()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Correct answer")));
    }

    @Test
    @DisplayName("a score below the pass mark is reported as a fail")
    void belowPassMarkFails() {
        long quizId = newQuiz(teacher.id(), "Hard quiz", 20, 1);
        long q1 = addQuestion(quizId, 1, "Hard question one", "5.00", 1);
        long q2 = addQuestion(quizId, 2, "Hard question two", "5.00", 1);
        publish(quizId);
        long attemptId = attemptRepository.insert(quizId, student.id(), 1,
                OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(20));
        attemptAnswerRepository.saveSelection(attemptId, q1, optionId(q1, 1));
        attemptAnswerRepository.saveSelection(attemptId, q2, optionId(q2, 2));

        ResultResponse result = resultService.forStudent(
                gradingService.grade(attemptId, AttemptStatus.SUBMITTED).attemptId(), student.id());

        assertThat(result.score()).isEqualByComparingTo("5.00");
        assertThat(result.maxScore()).isEqualByComparingTo("10.00");
        assertThat(result.percentage()).isEqualByComparingTo("50.0");
        assertThat(result.passed()).isTrue();

        long weakAttempt = attemptRepository.insert(quizId, newStudent("weak").id(), 1,
                OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(20));
        gradingService.grade(weakAttempt, AttemptStatus.SUBMITTED);
        ResultResponse weak = resultService.forStudent(weakAttempt,
                attemptRepository.findById(weakAttempt).orElseThrow().studentId());
        assertThat(weak.score()).isEqualByComparingTo("0.00");
        assertThat(weak.passed()).isFalse();
    }

    @Test
    @DisplayName("grading refuses a client supplied score by using only stored selections")
    void clientScoreIsIgnored() throws Exception {
        long quizId = newQuiz(teacher.id(), "Integrity quiz", 20, 1);
        long question = addQuestion(quizId, 1, "Integrity question", "10.00", 1);
        publish(quizId);
        long attemptId = attemptRepository.insert(quizId, student.id(), 1,
                OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(20));

        mockMvc.perform(post("/student/attempts/{id}/answers", attemptId)
                        .with(asStudent()).with(csrf())
                        .contentType("application/json")
                        .content("{\"questionId\":" + question + ",\"optionId\":null,\"score\":10,"
                                + "\"isCorrect\":true,\"awardedPoints\":10}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/student/attempts/{id}/submit", attemptId).with(asStudent()).with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(attemptRepository.findById(attemptId).orElseThrow().score()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("the owner of the examination can read a student's graded attempt")
    void teacherReadsStudentResult() {
        long attemptId = gradedAttempt();
        gradingService.grade(attemptId, AttemptStatus.SUBMITTED);

        ResultResponse result = resultService.forTeacher(attemptId, teacher.id());

        assertThat(result.quizTitle()).isEqualTo("Weighted grading quiz");
        assertThat(result.studentName()).isEqualTo(student.fullName());
        assertThat(result.questions()).hasSize(4);
    }

    @Test
    @DisplayName("results of an in-progress attempt cannot be read by the teacher either")
    void teacherCannotReadUnfinishedAttempt() {
        long quizId = newQuiz(teacher.id(), "Unfinished quiz", 20, 1);
        addQuestion(quizId, 1, "Unfinished question", "1.00", 1);
        publish(quizId);
        long attemptId = attemptRepository.insert(quizId, student.id(), 1,
                OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(20));

        assertThatThrownBy(() -> resultService.forTeacher(attemptId, teacher.id()))
                .isInstanceOf(com.assessify.exception.BusinessException.class)
                .hasMessageContaining("still in progress");
    }
}
