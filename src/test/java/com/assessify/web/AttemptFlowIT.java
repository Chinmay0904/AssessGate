package com.assessify.web;

import com.assessify.enums.AttemptStatus;
import com.assessify.model.ExamAttempt;
import com.assessify.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Examination attempts")
class AttemptFlowIT extends IntegrationTestBase {

    private long publishedQuiz(int maxAttempts, int durationMinutes) {
        long quizId = newQuiz(teacher.id(), "Timed quiz", durationMinutes, maxAttempts);
        addQuestion(quizId, 1, "First question text", "2.00", 1);
        addQuestion(quizId, 2, "Second question text", "2.00", 2);
        publish(quizId);
        return quizId;
    }

    private long startAttempt(long quizId) throws Exception {
        String redirect = mockMvc.perform(post("/student/exams/{id}/start", quizId).with(asStudent()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        return Long.parseLong(redirect.substring(redirect.lastIndexOf('/') + 1));
    }

    @Test
    @DisplayName("an eligible student can start a timed attempt")
    void studentStartsAttempt() throws Exception {
        long quizId = publishedQuiz(2, 25);
        long attemptId = startAttempt(quizId);

        ExamAttempt attempt = attemptRepository.findById(attemptId).orElseThrow();
        assertThat(attempt.status()).isEqualTo(AttemptStatus.IN_PROGRESS);
        assertThat(attempt.studentId()).isEqualTo(student.id());
        assertThat(attempt.attemptNumber()).isEqualTo(1);
        assertThat(Duration.between(attempt.startedAt(), attempt.expiresAt()).toMinutes()).isEqualTo(25);
        assertThat(attempt.expiresAt()).isAfter(OffsetDateTime.now());
    }

    @Test
    @DisplayName("starting again resumes the same active attempt instead of creating a new one")
    void startingAgainResumesAttempt() throws Exception {
        long quizId = publishedQuiz(3, 20);
        long first = startAttempt(quizId);
        long second = startAttempt(quizId);

        assertThat(second).isEqualTo(first);
        assertThat(attemptRepository.countByQuizAndStudent(quizId, student.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("a student cannot exceed the configured attempt limit")
    void attemptLimitIsEnforced() throws Exception {
        long quizId = publishedQuiz(1, 20);
        long attemptId = startAttempt(quizId);
        gradingService.grade(attemptId, AttemptStatus.SUBMITTED);

        mockMvc.perform(post("/student/exams/{id}/start", quizId).with(asStudent()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attribute("error", containsString("used all 1 attempts")));

        assertThat(attemptRepository.countByQuizAndStudent(quizId, student.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("a draft examination cannot be started")
    void draftCannotBeStarted() throws Exception {
        long quizId = newQuiz(teacher.id(), "Draft only", 20, 1);
        addQuestion(quizId, 1, "Hidden question text", "1.00", 1);

        mockMvc.perform(post("/student/exams/{id}/start", quizId).with(asStudent()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attribute("error", containsString("not open")));
        assertThat(attemptRepository.countByQuizAndStudent(quizId, student.id())).isZero();
    }

    @Test
    @DisplayName("an answer is saved automatically and returned counters are updated")
    void answerIsSaved() throws Exception {
        long quizId = publishedQuiz(1, 20);
        long attemptId = startAttempt(quizId);
        long questionId = questionIds(quizId).get(0);
        long option = optionId(questionId, 1);

        mockMvc.perform(post("/student/attempts/{id}/answers", attemptId)
                        .with(asStudent()).with(csrf())
                        .contentType("application/json")
                        .content("{\"questionId\":" + questionId + ",\"optionId\":" + option + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answeredCount").value(1))
                .andExpect(jsonPath("$.totalQuestions").value(2))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        assertThat(attemptAnswerRepository.countAnswered(attemptId)).isEqualTo(1);
    }

    @Test
    @DisplayName("a saved answer is restored when the examination page is reloaded")
    void answersAreRestoredAfterRefresh() throws Exception {
        long quizId = publishedQuiz(1, 20);
        long attemptId = startAttempt(quizId);
        long questionId = questionIds(quizId).get(0);
        long option = optionId(questionId, 2);

        attemptAnswerRepository.saveSelection(attemptId, questionId, option);

        mockMvc.perform(get("/student/attempts/{id}", attemptId).with(asStudent()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("First question text")))
                .andExpect(content().string(containsString("checked=\"checked\"")));
    }

    @Test
    @DisplayName("the exam page never contains the answer key")
    void examPageHidesAnswerKey() throws Exception {
        long quizId = publishedQuiz(1, 20);
        long attemptId = startAttempt(quizId);

        mockMvc.perform(get("/student/attempts/{id}", attemptId).with(asStudent()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Correct answer"))));
    }

    @Test
    @DisplayName("an answer for a question of another examination is rejected")
    void foreignQuestionAnswerRejected() throws Exception {
        long quizId = publishedQuiz(1, 20);
        long otherQuiz = newQuiz(teacher.id(), "Other quiz", 20, 1);
        long foreignQuestion = addQuestion(otherQuiz, 1, "Foreign question text", "1.00", 1);
        long attemptId = startAttempt(quizId);

        mockMvc.perform(post("/student/attempts/{id}/answers", attemptId)
                        .with(asStudent()).with(csrf())
                        .contentType("application/json")
                        .content("{\"questionId\":" + foreignQuestion + ",\"optionId\":" + optionId(foreignQuestion, 1) + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    @DisplayName("an option that belongs to another question is rejected")
    void mismatchedOptionRejected() throws Exception {
        long quizId = publishedQuiz(1, 20);
        long attemptId = startAttempt(quizId);
        long firstQuestion = questionIds(quizId).get(0);
        long secondQuestion = questionIds(quizId).get(1);

        mockMvc.perform(post("/student/attempts/{id}/answers", attemptId)
                        .with(asStudent()).with(csrf())
                        .contentType("application/json")
                        .content("{\"questionId\":" + firstQuestion + ",\"optionId\":" + optionId(secondQuestion, 1) + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("does not belong")));
    }

    @Test
    @DisplayName("answers cannot be saved once the attempt has been submitted")
    void answersBlockedAfterSubmission() throws Exception {
        long quizId = publishedQuiz(1, 20);
        long attemptId = startAttempt(quizId);
        long questionId = questionIds(quizId).get(0);
        attemptService.submit(attemptId, student.id());

        mockMvc.perform(post("/student/attempts/{id}/answers", attemptId)
                        .with(asStudent()).with(csrf())
                        .contentType("application/json")
                        .content("{\"questionId\":" + questionId + ",\"optionId\":" + optionId(questionId, 1) + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("already been submitted")));
    }

    @Test
    @DisplayName("answers are refused and the attempt is graded once the server clock passes expiry")
    void answersBlockedAfterExpiry() throws Exception {
        long quizId = publishedQuiz(1, 20);
        long questionId = questionIds(quizId).get(0);
        long attemptId = attemptRepository.insert(quizId, student.id(), 1,
                OffsetDateTime.now().minusMinutes(30), OffsetDateTime.now().minusMinutes(1));

        mockMvc.perform(post("/student/attempts/{id}/answers", attemptId)
                        .with(asStudent()).with(csrf())
                        .contentType("application/json")
                        .content("{\"questionId\":" + questionId + ",\"optionId\":" + optionId(questionId, 1) + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("EXPIRED"));

        ExamAttempt attempt = attemptRepository.findById(attemptId).orElseThrow();
        assertThat(attempt.status()).isEqualTo(AttemptStatus.EXPIRED);
        assertThat(attempt.score()).isNotNull();
    }

    @Test
    @DisplayName("an expired attempt redirects away from the exam page to its result")
    void expiredAttemptRedirectsToResult() throws Exception {
        long quizId = publishedQuiz(1, 20);
        long attemptId = attemptRepository.insert(quizId, student.id(), 1,
                OffsetDateTime.now().minusMinutes(30), OffsetDateTime.now().minusMinutes(2));

        mockMvc.perform(get("/student/attempts/{id}", attemptId).with(asStudent()))
                .andExpect(redirectedUrl("/student/attempts/" + attemptId + "/result"));
    }

    @Test
    @DisplayName("manual submission grades the attempt and redirects to the result")
    void manualSubmissionWorks() throws Exception {
        long quizId = publishedQuiz(1, 20);
        long attemptId = startAttempt(quizId);
        long questionId = questionIds(quizId).get(0);
        attemptAnswerRepository.saveSelection(attemptId, questionId, optionId(questionId, 1));

        mockMvc.perform(post("/student/attempts/{id}/submit", attemptId).with(asStudent()).with(csrf()))
                .andExpect(redirectedUrl("/student/attempts/" + attemptId + "/result"));

        ExamAttempt attempt = attemptRepository.findById(attemptId).orElseThrow();
        assertThat(attempt.status()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(attempt.score()).isEqualByComparingTo("2.00");
        assertThat(attempt.maxScore()).isEqualByComparingTo("4.00");
        assertThat(attempt.submittedAt()).isNotNull();
    }

    @Test
    @DisplayName("a student cannot answer questions of another student's attempt")
    void cannotAnswerForeignAttempt() throws Exception {
        long quizId = publishedQuiz(1, 20);
        long attemptId = startAttempt(quizId);
        long questionId = questionIds(quizId).get(0);

        mockMvc.perform(post("/student/attempts/{id}/answers", attemptId)
                        .with(asStudent(newStudent("intruder"))).with(csrf())
                        .contentType("application/json")
                        .content("{\"questionId\":" + questionId + ",\"optionId\":" + optionId(questionId, 1) + "}"))
                .andExpect(status().isForbidden());
        assertThat(attemptAnswerRepository.countAnswered(attemptId)).isZero();
    }

    @Test
    @DisplayName("the instructions page shows the rules before the attempt starts")
    void instructionsPageRenders() throws Exception {
        long quizId = publishedQuiz(2, 30);

        mockMvc.perform(get("/student/exams/{id}/instructions", quizId).with(asStudent()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Instructions")))
                .andExpect(content().string(containsString("Start examination")));
    }
    @Test
    void lostAcknowledgementIsSafeAndStaleSelectionsAreRejected() throws Exception {
        long quiz = publishedQuiz(1, 20);
        long attempt = startAttempt(quiz);
        long question = questionIds(quiz).getFirst();
        long first = optionId(question, 1);
        long second = optionId(question, 2);
        attemptService.saveAnswer(attempt, student.id(), question, first, 0);
        attemptService.saveAnswer(attempt, student.id(), question, first, 0);
        attemptService.saveAnswer(attempt, student.id(), question, second, 1);

        mockMvc.perform(post("/student/attempts/{id}/answers", attempt).with(asStudent()).with(csrf())
                        .contentType("application/json")
                        .content("""
                                {"questionId":%d,"optionId":%d,"revision":0}
                                """.formatted(question, first)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        var restored = attemptAnswerRepository.find(attempt, question).orElseThrow();
        assertThat(restored.selectedOptionId()).isEqualTo(second);
        assertThat(restored.revision()).isEqualTo(2);
    }

    @Test
    void timeEndpointIsPrivateAndReturnsZeroAfterSubmission() throws Exception {
        long id = startAttempt(publishedQuiz(1, 20));
        mockMvc.perform(get("/student/attempts/{id}/time", id).with(asStudent(newStudent("Other"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/student/attempts/{id}/time", id).with(asStudent()))
                .andExpect(jsonPath("$.remainingMillis").value(org.hamcrest.Matchers.greaterThan(0)));
        attemptService.submit(id, student.id());
        mockMvc.perform(get("/student/attempts/{id}/time", id).with(asStudent()))
                .andExpect(jsonPath("$.remainingMillis").value(0));
    }

    @Test
    void personalHistoryIncludesOlderResultsAndPreservesHundredths() throws Exception {
        long quiz = newQuiz(teacher.id(), "Fractional marks", 10, 6);
        long question = addQuestion(quiz, 1, "Fractional question", "10.25", 1);
        publish(quiz);
        long first = startAttempt(quiz);
        attemptService.saveAnswer(first, student.id(), question, optionId(question, 1), 0);
        attemptService.submit(first, student.id());
        for (int i = 0; i < 5; i++) {
            attemptService.submit(startAttempt(quiz), student.id());
        }
        mockMvc.perform(get("/student/results").with(asStudent()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("10.25 / 10.25")))
                .andExpect(content().string(containsString("/student/attempts/" + first + "/result")));
        mockMvc.perform(get("/student/results").with(asStudent(newStudent("Other"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Fractional marks"))));
    }
}
