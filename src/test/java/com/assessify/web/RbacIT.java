package com.assessify.web;

import com.assessify.enums.AttemptStatus;
import com.assessify.model.User;
import com.assessify.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Role based access control")
class RbacIT extends IntegrationTestBase {

    private long publishedQuizWithQuestion(long teacherId) {
        long quizId = newQuiz(teacherId, "Algorithms Quiz", 30, 2);
        addQuestion(quizId, 1, "Which sort is stable and O(n log n)?", "2.00", 2);
        publish(quizId);
        return quizId;
    }

    private long submitAttempt(long quizId, long studentId) {
        long attemptId = attemptRepository.insert(quizId, studentId, 1,
                OffsetDateTime.now().minusMinutes(5), OffsetDateTime.now().plusMinutes(25));
        gradingService.grade(attemptId, AttemptStatus.SUBMITTED);
        return attemptId;
    }

    @Test
    @DisplayName("an anonymous visitor is redirected to login from protected pages")
    void anonymousRedirectedToLogin() throws Exception {
        mockMvc.perform(get("/teacher/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
        mockMvc.perform(get("/student/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    @DisplayName("a teacher can open the teacher dashboard and sees real data")
    void teacherCanOpenDashboard() throws Exception {
        long quizId = publishedQuizWithQuestion(teacher.id());
        mockMvc.perform(get("/teacher/dashboard").with(asTeacher()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Teacher dashboard")))
                .andExpect(content().string(containsString("Algorithms Quiz")));
    }

    @Test
    @DisplayName("a student can open the student dashboard")
    void studentCanOpenDashboard() throws Exception {
        publish(publishedQuizWithQuestion(teacher.id()));
        mockMvc.perform(get("/student/dashboard").with(asStudent()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Student dashboard")));
    }

    @Test
    @DisplayName("a student is forbidden from every teacher endpoint")
    void studentCannotReachTeacherEndpoints() throws Exception {
        mockMvc.perform(get("/teacher/dashboard").with(asStudent()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/teacher/quizzes").with(asStudent()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/teacher/quizzes/new").with(asStudent()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/teacher/published").with(asStudent()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("a teacher is forbidden from student endpoints")
    void teacherCannotReachStudentEndpoints() throws Exception {
        mockMvc.perform(get("/student/dashboard").with(asTeacher()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/student/exams").with(asTeacher()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/student/profile").with(asTeacher()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("a teacher cannot edit or inspect another teacher's examination")
    void teacherCannotTouchForeignQuiz() throws Exception {
        User otherTeacher = newTeacher("Other");
        long quizId = newQuiz(teacher.id(), "Private Quiz", 20, 1);

        mockMvc.perform(get("/teacher/quizzes/{id}/edit", quizId).with(asTeacher(otherTeacher)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/teacher/quizzes/{id}/questions", quizId).with(asTeacher(otherTeacher)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/teacher/quizzes/{id}/attempts", quizId).with(asTeacher(otherTeacher)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("a student cannot open another student's attempt")
    void studentCannotOpenForeignAttempt() throws Exception {
        long quizId = publishedQuizWithQuestion(teacher.id());
        long attemptId = attemptRepository.insert(quizId, student.id(), 1,
                OffsetDateTime.now(), OffsetDateTime.now().plusMinutes(20));

        mockMvc.perform(get("/student/attempts/{id}", attemptId).with(asStudent(newStudent("intruder"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("a student cannot open another student's result")
    void studentCannotOpenForeignResult() throws Exception {
        long quizId = publishedQuizWithQuestion(teacher.id());
        long attemptId = submitAttempt(quizId, student.id());

        mockMvc.perform(get("/student/attempts/{id}/result", attemptId).with(asStudent(newStudent("curious"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/student/attempts/{id}/review", attemptId).with(asStudent(newStudent("curious"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("the owning student can open their own result")
    void ownerCanOpenResult() throws Exception {
        long quizId = publishedQuizWithQuestion(teacher.id());
        long attemptId = submitAttempt(quizId, student.id());

        mockMvc.perform(get("/student/attempts/{id}/result", attemptId).with(asStudent()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Examination result")));
    }

    @Test
    @DisplayName("a teacher cannot read attempts from another teacher's quiz")
    void teacherCannotReadForeignAttemptDetail() throws Exception {
        User otherTeacher = newTeacher("Other");
        long quizId = publishedQuizWithQuestion(teacher.id());
        long attemptId = submitAttempt(quizId, student.id());

        mockMvc.perform(get("/teacher/attempts/{id}", attemptId).with(asTeacher(otherTeacher)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/teacher/attempts/{id}", attemptId).with(asTeacher()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("students only ever see their own attempt summaries")
    void studentDashboardIsScopedToTheOwner() throws Exception {
        long quizId = publishedQuizWithQuestion(teacher.id());
        submitAttempt(quizId, student.id());
        User other = newStudent("Other");

        mockMvc.perform(get("/student/dashboard").with(asStudent(other)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(student.email()))));
    }

    @Test
    @DisplayName("an examination of another teacher is not listed")
    void foreignQuizIsNotListed() throws Exception {
        newQuiz(teacher.id(), "Only Mine", 15, 1);
        User other = newTeacher("Other");

        mockMvc.perform(get("/teacher/quizzes").with(asTeacher(other)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Only Mine"))));
    }

}
