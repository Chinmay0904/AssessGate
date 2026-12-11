package com.assessify.web;

import com.assessify.enums.QuizStatus;
import com.assessify.model.Quiz;
import com.assessify.model.User;
import com.assessify.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Examination management")
class QuizManagementIT extends IntegrationTestBase {

    private long createViaHttp(String title, int duration, int attempts) throws Exception {
        mockMvc.perform(post("/teacher/quizzes").with(asTeacher()).with(csrf())
                        .param("title", title)
                        .param("description", "Created through the web layer")
                        .param("durationMinutes", String.valueOf(duration))
                        .param("maxAttempts", String.valueOf(attempts)))
                .andExpect(status().is3xxRedirection());
        return quizRepository.findSummariesByTeacher(teacher.id()).stream()
                .filter(summary -> summary.title().equals(title))
                .findFirst()
                .orElseThrow()
                .id();
    }

    @Test
    @DisplayName("a teacher can create a draft examination")
    void teacherCreatesDraft() throws Exception {
        long quizId = createViaHttp("Database Systems", 45, 2);

        Quiz quiz = quizRepository.findById(quizId).orElseThrow();
        assertThat(quiz.status()).isEqualTo(QuizStatus.DRAFT);
        assertThat(quiz.teacherId()).isEqualTo(teacher.id());
        assertThat(quiz.durationMinutes()).isEqualTo(45);
        assertThat(quiz.maxAttempts()).isEqualTo(2);
    }

    @Test
    @DisplayName("an invalid duration is rejected by validation")
    void invalidDurationRejected() throws Exception {
        mockMvc.perform(post("/teacher/quizzes").with(asTeacher()).with(csrf())
                        .param("title", "Too Long")
                        .param("durationMinutes", "999")
                        .param("maxAttempts", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("at most 480 minutes")));
        assertThat(quizRepository.findSummariesByTeacher(teacher.id())).isEmpty();
    }

    @Test
    @DisplayName("a teacher can update an own draft")
    void teacherUpdatesOwnDraft() throws Exception {
        long quizId = newQuiz(teacher.id(), "Draft title", 20, 1);

        mockMvc.perform(post("/teacher/quizzes/{id}", quizId).with(asTeacher()).with(csrf())
                        .param("title", "Updated title")
                        .param("description", "New description")
                        .param("durationMinutes", "25")
                        .param("maxAttempts", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/teacher/quizzes/" + quizId + "/questions"));

        Quiz quiz = quizRepository.findById(quizId).orElseThrow();
        assertThat(quiz.title()).isEqualTo("Updated title");
        assertThat(quiz.durationMinutes()).isEqualTo(25);
        assertThat(quiz.maxAttempts()).isEqualTo(3);
    }

    @Test
    @DisplayName("a teacher cannot edit another teacher's examination")
    void teacherCannotEditForeignQuiz() throws Exception {
        User other = newTeacher("Other");
        long quizId = newQuiz(teacher.id(), "Owner only", 20, 1);

        mockMvc.perform(post("/teacher/quizzes/{id}", quizId).with(asTeacher(other)).with(csrf())
                        .param("title", "Hijacked")
                        .param("durationMinutes", "10")
                        .param("maxAttempts", "1"))
                .andExpect(status().isForbidden());

        assertThat(quizRepository.findById(quizId).orElseThrow().title()).isEqualTo("Owner only");
    }

    @Test
    @DisplayName("a draft without questions cannot be published")
    void publishWithoutQuestionsFails() throws Exception {
        long quizId = newQuiz(teacher.id(), "Empty quiz", 20, 1);

        mockMvc.perform(post("/teacher/quizzes/{id}/publish", quizId).with(asTeacher()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", containsString("at least one question")));

        assertThat(quizRepository.findById(quizId).orElseThrow().status()).isEqualTo(QuizStatus.DRAFT);
    }

    @Test
    @DisplayName("a question with only three options blocks publication")
    void questionWithThreeOptionsBlocksPublish() throws Exception {
        long quizId = newQuiz(teacher.id(), "Bad options", 20, 1);
        long questionId = questionRepository.insert(quizId, "Question text here", 1, new java.math.BigDecimal("2.00"));
        answerOptionRepository.insert(questionId, "A", 1, true);
        answerOptionRepository.insert(questionId, "B", 2, false);
        answerOptionRepository.insert(questionId, "C", 3, false);

        assertThatThrownBy(() -> quizService.publish(teacher.id(), quizId))
                .hasMessageContaining("exactly four non-empty options");
        assertThat(quizRepository.findById(quizId).orElseThrow().status()).isEqualTo(QuizStatus.DRAFT);
    }

    @Test
    @DisplayName("a question without a correct option blocks publication")
    void questionWithoutCorrectOptionBlocksPublish() throws Exception {
        long quizId = newQuiz(teacher.id(), "No answer key", 20, 1);
        long questionId = questionRepository.insert(quizId, "Question text here", 1, new java.math.BigDecimal("2.00"));
        for (int i = 1; i <= 4; i++) {
            answerOptionRepository.insert(questionId, "Option " + i, i, false);
        }

        assertThatThrownBy(() -> quizService.publish(teacher.id(), quizId))
                .hasMessageContaining("exactly one correct option");
    }

    @Test
    @DisplayName("a structurally valid examination can be published")
    void publishValidQuizSucceeds() throws Exception {
        long quizId = newQuiz(teacher.id(), "Valid quiz", 20, 1);
        addQuestion(quizId, 1, "What is 2 + 2?", "10.00", 3);

        mockMvc.perform(post("/teacher/quizzes/{id}/publish", quizId).with(asTeacher()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/teacher/quizzes/" + quizId + "/preview"));

        Quiz quiz = quizRepository.findById(quizId).orElseThrow();
        assertThat(quiz.status()).isEqualTo(QuizStatus.PUBLISHED);
        assertThat(quiz.publishedAt()).isNotNull();
    }

    @Test
    @DisplayName("an examination worth fewer than ten marks cannot be published")
    void publishBelowTenMarksFails() throws Exception {
        long quizId = newQuiz(teacher.id(), "Too few marks", 20, 1);
        addQuestion(quizId, 1, "What is 2 + 2?", "2.00", 3);

        mockMvc.perform(post("/teacher/quizzes/{id}/publish", quizId).with(asTeacher()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", containsString("at least 10 marks")));

        assertThat(quizRepository.findById(quizId).orElseThrow().status()).isEqualTo(QuizStatus.DRAFT);
    }

    @Test
    @DisplayName("a published examination cannot be edited or receive new questions")
    void publishedQuizIsReadOnly() throws Exception {
        long quizId = newQuiz(teacher.id(), "Locked quiz", 20, 1);
        addQuestion(quizId, 1, "Pick one option", "1.00", 1);
        publish(quizId);

        mockMvc.perform(post("/teacher/quizzes/{id}", quizId).with(asTeacher()).with(csrf())
                        .param("title", "Changed after publish")
                        .param("durationMinutes", "20")
                        .param("maxAttempts", "1"))
                .andExpect(status().isBadRequest());

        assertThat(quizRepository.findById(quizId).orElseThrow().title()).isEqualTo("Locked quiz");
    }

    @Test
    @DisplayName("a published examination can be archived")
    void publishedQuizCanBeArchived() throws Exception {
        long quizId = newQuiz(teacher.id(), "Archive me", 20, 1);
        addQuestion(quizId, 1, "Pick one option", "1.00", 2);
        publish(quizId);

        mockMvc.perform(post("/teacher/quizzes/{id}/archive", quizId).with(asTeacher()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/teacher/quizzes"));

        assertThat(quizRepository.findById(quizId).orElseThrow().status()).isEqualTo(QuizStatus.ARCHIVED);
    }

    @Test
    @DisplayName("a draft can be deleted")
    void draftCanBeDeleted() throws Exception {
        long quizId = newQuiz(teacher.id(), "Throwaway", 20, 1);

        mockMvc.perform(post("/teacher/quizzes/{id}/delete", quizId).with(asTeacher()).with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(quizRepository.findById(quizId)).isEmpty();
    }

    @Test
    @DisplayName("a published examination with history cannot be deleted")
    void publishedQuizCannotBeDeleted() throws Exception {
        long quizId = newQuiz(teacher.id(), "Keep me", 20, 1);
        addQuestion(quizId, 1, "Pick one option", "1.00", 1);
        publish(quizId);

        mockMvc.perform(post("/teacher/quizzes/{id}/delete", quizId).with(asTeacher()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", containsString("Only draft examinations")));

        assertThat(quizRepository.findById(quizId)).isPresent();
    }

    @Test
    @DisplayName("questions can be added through the web layer with four options")
    void addQuestionThroughWeb() throws Exception {
        long quizId = newQuiz(teacher.id(), "Add questions", 20, 1);

        mockMvc.perform(post("/teacher/quizzes/{id}/questions", quizId).with(asTeacher()).with(csrf())
                        .param("questionText", "Which keyword declares a constant in Java?")
                        .param("points", "2.5")
                        .param("option1", "final")
                        .param("option2", "const")
                        .param("option3", "static")
                        .param("option4", "immutable")
                        .param("correctOption", "1"))
                .andExpect(status().is3xxRedirection());

        assertThat(questionRepository.countByQuiz(quizId)).isEqualTo(1);
        assertThat(answerOptionRepository.countByQuestion(questionIds(quizId).get(0))).isEqualTo(4);
        assertThat(answerOptionRepository.countCorrect(questionIds(quizId).get(0))).isEqualTo(1);
        assertThat(questionRepository.totalPoints(quizId)).isEqualByComparingTo("2.50");
    }

    @Test
    @DisplayName("a question with a missing option is rejected")
    void questionWithMissingOptionRejected() throws Exception {
        long quizId = newQuiz(teacher.id(), "Validation", 20, 1);

        mockMvc.perform(post("/teacher/quizzes/{id}/questions", quizId).with(asTeacher()).with(csrf())
                        .param("questionText", "Incomplete question text")
                        .param("points", "1")
                        .param("option1", "Only A")
                        .param("option2", "Only B")
                        .param("option3", "Only C")
                        .param("correctOption", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Option D is required")));

        assertThat(questionRepository.countByQuiz(quizId)).isZero();
    }

    @Test
    @DisplayName("questions can be reordered")
    void questionsCanBeReordered() throws Exception {
        long quizId = newQuiz(teacher.id(), "Ordering", 20, 1);
        long first = addQuestion(quizId, 1, "First question text", "1.00", 1);
        long second = addQuestion(quizId, 2, "Second question text", "1.00", 1);

        mockMvc.perform(post("/teacher/quizzes/{id}/questions/{qid}/move", quizId, second)
                        .with(asTeacher()).with(csrf())
                        .param("direction", "up"))
                .andExpect(status().is3xxRedirection());

        assertThat(questionIds(quizId)).containsExactly(second, first);
    }

    @Test
    @DisplayName("a question can be deleted from a draft")
    void questionCanBeDeleted() throws Exception {
        long quizId = newQuiz(teacher.id(), "Deletion", 20, 1);
        long questionId = addQuestion(quizId, 1, "Temporary question", "1.00", 1);

        mockMvc.perform(post("/teacher/quizzes/{id}/questions/{qid}/delete", quizId, questionId)
                        .with(asTeacher()).with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(questionRepository.countByQuiz(quizId)).isZero();
    }

    @Test
    @DisplayName("the preview page shows the answer key to the owner only")
    void previewShowsAnswerKeyToOwner() throws Exception {
        long quizId = newQuiz(teacher.id(), "Preview quiz", 20, 1);
        addQuestion(quizId, 1, "Preview question text", "2.00", 3);

        mockMvc.perform(get("/teacher/quizzes/{id}/preview", quizId).with(asTeacher()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Preview question text")))
                .andExpect(content().string(containsString("Correct answer")));
    }

    @Test
    @DisplayName("archived examinations are not visible to students")
    void archivedQuizHiddenFromStudents() throws Exception {
        long quizId = newQuiz(teacher.id(), "Archived quiz", 20, 1);
        addQuestion(quizId, 1, "Archived question text", "1.00", 1);
        publish(quizId);
        quizService.archive(teacher.id(), quizId);

        mockMvc.perform(get("/student/exams").with(asStudent()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Archived quiz"))));
        mockMvc.perform(get("/student/exams/{id}/instructions", quizId).with(asStudent()))
                .andExpect(status().isNotFound());
    }
}
