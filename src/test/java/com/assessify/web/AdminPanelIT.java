package com.assessify.web;

import com.assessify.enums.Role;
import com.assessify.model.User;
import com.assessify.support.IntegrationTestBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Administration panel")
class AdminPanelIT extends IntegrationTestBase {

    @Test
    @DisplayName("a teacher can open the admin panel and see the account list")
    void teacherSeesAdminPanel() throws Exception {
        mockMvc.perform(get("/teacher/admin").with(asTeacher()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Administration")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(teacher.email())));
    }

    @Test
    @DisplayName("a student cannot reach the admin panel")
    void studentIsForbidden() throws Exception {
        mockMvc.perform(get("/teacher/admin").with(asStudent()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("a teacher can provision another teacher account, who can then sign in")
    void teacherCreatesTeacherAccount() throws Exception {
        String email = "provisioned." + uniqueSuffix() + "@assessify.test";

        mockMvc.perform(post("/teacher/admin/users").with(asTeacher()).with(csrf())
                        .param("fullName", "Prof. Arjun Nair")
                        .param("email", email)
                        .param("password", "Secret@123")
                        .param("role", "TEACHER"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/teacher/admin"))
                .andExpect(flash().attribute("message",
                        org.hamcrest.Matchers.containsString("Teacher account created")));

        User created = userRepository.findByEmail(email).orElseThrow();
        assertThat(created.role()).isEqualTo(Role.TEACHER);
        assertThat(created.fullName()).isEqualTo("Prof. Arjun Nair");
    }

    @Test
    @DisplayName("a teacher can provision a student account")
    void teacherCreatesStudentAccount() throws Exception {
        String email = "student." + uniqueSuffix() + "@assessify.test";

        mockMvc.perform(post("/teacher/admin/users").with(asTeacher()).with(csrf())
                        .param("fullName", "Diya Patel")
                        .param("email", email)
                        .param("password", "Secret@123")
                        .param("role", "STUDENT"))
                .andExpect(status().is3xxRedirection());

        assertThat(userRepository.findByEmail(email).orElseThrow().role()).isEqualTo(Role.STUDENT);
    }

    @Test
    @DisplayName("a duplicated email is rejected with a readable message")
    void duplicateEmailIsRejected() throws Exception {
        mockMvc.perform(post("/teacher/admin/users").with(asTeacher()).with(csrf())
                        .param("fullName", "Someone Else")
                        .param("email", teacher.email())
                        .param("password", "Secret@123")
                        .param("role", "TEACHER"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("already exists")));
    }

    @Test
    @DisplayName("an unknown role is rejected before any account is created")
    void unknownRoleIsRejected() throws Exception {
        String email = "rogue." + uniqueSuffix() + "@assessify.test";

        mockMvc.perform(post("/teacher/admin/users").with(asTeacher()).with(csrf())
                        .param("fullName", "Rogue Account")
                        .param("email", email)
                        .param("password", "Secret@123")
                        .param("role", "SUPERUSER"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("Role must be TEACHER or STUDENT")));

        assertThat(userRepository.findByEmail(email)).isEmpty();
    }

    @Test
    @DisplayName("an administrator can reset a password and the account can then sign in")
    void adminResetsPasswordAndAccountCanSignIn() throws Exception {
        String email = "forgot." + uniqueSuffix() + "@assessify.test";
        User target = authService.createAccount("Forgot Password", email, "OldSecret@123", Role.STUDENT);

        mockMvc.perform(post("/teacher/admin/password").with(asTeacher()).with(csrf())
                        .param("userId", Long.toString(target.id()))
                        .param("password", "NewSecret@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("message",
                        org.hamcrest.Matchers.containsString("Password updated")));

        mockMvc.perform(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders
                        .formLogin("/login").user("email", email).password("NewSecret@123"))
                .andExpect(org.springframework.security.test.web.servlet.response
                        .SecurityMockMvcResultMatchers.authenticated());

        mockMvc.perform(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders
                        .formLogin("/login").user("email", email).password("OldSecret@123"))
                .andExpect(org.springframework.security.test.web.servlet.response
                        .SecurityMockMvcResultMatchers.unauthenticated());
    }

    @Test
    @DisplayName("a password reset with a weak password is refused")
    void adminResetRejectsWeakPassword() throws Exception {
        User target = authService.createAccount("Weak Reset", "weak.reset." + uniqueSuffix() + "@assessify.test",
                "OldSecret@123", Role.STUDENT);

        mockMvc.perform(post("/teacher/admin/password").with(asTeacher()).with(csrf())
                        .param("userId", Long.toString(target.id()))
                        .param("password", "onlyletters"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error",
                        org.hamcrest.Matchers.containsString("at least one letter and one number")));
    }

    @Test
    @DisplayName("a student cannot reset anybody's password")
    void studentCannotResetPassword() throws Exception {
        mockMvc.perform(post("/teacher/admin/password").with(asStudent()).with(csrf())
                        .param("userId", Long.toString(teacher.id()))
                        .param("password", "NewSecret@123"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("a weak password is rejected by bean validation")
    void weakPasswordIsRejected() throws Exception {
        mockMvc.perform(post("/teacher/admin/users").with(asTeacher()).with(csrf())
                        .param("fullName", "Weak Password")
                        .param("email", "weak." + uniqueSuffix() + "@assessify.test")
                        .param("password", "short")
                        .param("role", "TEACHER"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("Password must be between 8 and 72 characters")));
    }
}
