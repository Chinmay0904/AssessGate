package com.assessify.web;

import com.assessify.enums.Role;
import com.assessify.model.User;
import com.assessify.support.IntegrationTestBase;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Authentication: registration, login and sessions")
class AuthenticationIT extends IntegrationTestBase {

    @org.springframework.beans.factory.annotation.Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("the landing page is public")
    void landingPageIsPublic() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("AssessGate")));
    }

    @Test
    @DisplayName("a signed-in visitor is sent from the landing page to the dashboard")
    void landingPageRedirectsAuthenticatedUsers() throws Exception {
        mockMvc.perform(get("/").with(asStudent()))
                .andExpect(redirectedUrl("/dashboard"));
        mockMvc.perform(get("/").with(asTeacher()))
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    @DisplayName("the header account block links to the role's profile page")
    void headerAccountLinksToProfile() throws Exception {
        mockMvc.perform(get("/student/dashboard").with(asStudent()))
                .andExpect(content().string(containsString("class=\"nav-user\"")))
                .andExpect(content().string(containsString("href=\"/student/profile\"")));
        mockMvc.perform(get("/teacher/dashboard").with(asTeacher()))
                .andExpect(content().string(containsString("href=\"/teacher/admin\"")));
    }

    @Test
    @DisplayName("a student can register with valid details")
    void studentRegistrationSucceeds() throws Exception {
        mockMvc.perform(post("/register").with(csrf())
                        .param("fullName", "Nisha Verma")
                        .param("email", "Nisha.Verma@University.edu")
                        .param("password", "Secret@123")
                        .param("confirmPassword", "Secret@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered"));

        User created = userRepository.findByEmail("nisha.verma@university.edu").orElseThrow();
        assertThat(created.role()).isEqualTo(Role.STUDENT);
        assertThat(created.passwordHash()).startsWith("$2");
        assertThat(passwordEncoder.matches("Secret@123", created.passwordHash())).isTrue();
    }

    @Test
    @DisplayName("registration with an existing email is rejected")
    void duplicateEmailRegistrationFails() throws Exception {
        mockMvc.perform(post("/register").with(csrf())
                        .param("fullName", "Another Student")
                        .param("email", student.email())
                        .param("password", "Secret@123")
                        .param("confirmPassword", "Secret@123"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("already exists")));
    }

    @Test
    @DisplayName("an invalid email address is rejected by bean validation")
    void invalidEmailRejected() throws Exception {
        mockMvc.perform(post("/register").with(csrf())
                        .param("fullName", "Nisha Verma")
                        .param("email", "not-an-email")
                        .param("password", "Secret@123")
                        .param("confirmPassword", "Secret@123"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("valid email")));
        assertThat(userRepository.existsByEmail("not-an-email")).isFalse();
    }

    @Test
    @DisplayName("a weak password is rejected")
    void weakPasswordRejected() throws Exception {
        mockMvc.perform(post("/register").with(csrf())
                        .param("fullName", "Nisha Verma")
                        .param("email", "weak@university.edu")
                        .param("password", "abcdefgh")
                        .param("confirmPassword", "abcdefgh"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("at least one letter and one number")));
        assertThat(userRepository.findByEmail("weak@university.edu")).isEmpty();
    }

    @Test
    @DisplayName("mismatched password confirmation is rejected")
    void passwordConfirmationMismatchRejected() throws Exception {
        mockMvc.perform(post("/register").with(csrf())
                        .param("fullName", "Nisha Verma")
                        .param("email", "mismatch@university.edu")
                        .param("password", "Secret@123")
                        .param("confirmPassword", "Secret@124"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Passwords do not match")));
        assertThat(userRepository.findByEmail("mismatch@university.edu")).isEmpty();
    }

    @Test
    @DisplayName("a role parameter cannot promote a registration to teacher")
    void roleParameterIsIgnored() throws Exception {
        mockMvc.perform(post("/register").with(csrf())
                        .param("fullName", "Sneaky User")
                        .param("email", "sneaky@university.edu")
                        .param("password", "Secret@123")
                        .param("confirmPassword", "Secret@123")
                        .param("role", "TEACHER"))
                .andExpect(status().is3xxRedirection());

        assertThat(userRepository.findByEmail("sneaky@university.edu").orElseThrow().role())
                .isEqualTo(Role.STUDENT);
    }

    @Test
    @DisplayName("correct credentials create an authenticated session")
    void loginSucceeds() throws Exception {
        MvcResult result = mockMvc.perform(post("/login").with(csrf())
                        .param("email", student.email())
                        .param("password", DEFAULT_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn();

        HttpSession session = result.getRequest().getSession(false);
        assertThat(session).isNotNull();
    }

    @Test
    @DisplayName("an incorrect password is rejected")
    void loginWithWrongPasswordFails() throws Exception {
        mockMvc.perform(post("/login").with(csrf())
                        .param("email", student.email())
                        .param("password", "WrongPassword1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    @DisplayName("a failed login never reveals whether the email exists")
    void unknownEmailFailsWithTheSameRedirect() throws Exception {
        mockMvc.perform(post("/login").with(csrf())
                        .param("email", "ghost@nowhere.edu")
                        .param("password", "Secret@123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    @DisplayName("logout invalidates the session")
    void logoutInvalidatesSession() throws Exception {
        MvcResult login = mockMvc.perform(post("/login").with(csrf())
                        .param("email", student.email())
                        .param("password", DEFAULT_PASSWORD))
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(session).isNotNull();

        mockMvc.perform(post("/logout").session(session).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?logout"));

        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    @DisplayName("every rendered form carries a CSRF token")
    void formsCarryCsrfToken() throws Exception {
        mockMvc.perform(get("/teacher/quizzes/new").with(asTeacher()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"_csrf\"")));
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test
    @DisplayName("an anonymous state changing request is never processed")
    void anonymousWriteWithoutCsrfIsRejected() throws Exception {
        mockMvc.perform(post("/register")
                        .param("fullName", "No Token User")
                        .param("email", "notoken@university.edu")
                        .param("password", "Secret@123")
                        .param("confirmPassword", "Secret@123"))
                .andExpect(status().is3xxRedirection());

        assertThat(userRepository.findByEmail("notoken@university.edu")).isEmpty();
    }

    @Test
    @DisplayName("the dashboard routes each role to its own home")
    void dashboardRoutesByRole() throws Exception {
        mockMvc.perform(get("/dashboard").with(asTeacher()))
                .andExpect(redirectedUrl("/teacher/dashboard"));
        mockMvc.perform(get("/dashboard").with(asStudent()))
                .andExpect(redirectedUrl("/student/dashboard"));
    }

    @Test
    @DisplayName("the sign-in page never renders demo credentials")
    void loginPageHidesDemoCredentials() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Trouble signing in"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Teacher@123"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("/register/teacher"))));
    }

    @Test
    @DisplayName("only a signed-in teacher can provision another teacher")
    void teacherProvisioningRequiresTeacher() throws Exception {
        mockMvc.perform(get("/register/teacher"))
                .andExpect(redirectedUrl("http://localhost/login"));
        mockMvc.perform(post("/register/teacher").with(csrf())
                        .param("fullName", "Nisha Verma")
                        .param("email", "Nisha.Teacher@University.edu")
                        .param("password", "Secret@123")
                        .param("confirmPassword", "Secret@123"))
                .andExpect(redirectedUrl("http://localhost/login"));
        assertThat(userRepository.findByEmail("nisha.teacher@university.edu")).isEmpty();

        mockMvc.perform(post("/teacher/admin/users").with(asTeacher()).with(csrf())
                        .param("fullName", "Nisha Verma")
                        .param("email", "Nisha.Teacher@University.edu")
                        .param("password", "Secret@123")
                        .param("role", "TEACHER"))
                .andExpect(status().is3xxRedirection());

        User created = userRepository.findByEmail("nisha.teacher@university.edu").orElseThrow();
        assertThat(created.role()).isEqualTo(Role.TEACHER);
        assertThat(passwordEncoder.matches("Secret@123", created.passwordHash())).isTrue();

        // The new teacher is an administrator straight away and can author an examination.
        mockMvc.perform(get("/teacher/admin").with(asTeacher(created)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Create an account")));
        mockMvc.perform(get("/teacher/quizzes/new").with(asTeacher(created)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("students cannot create a teacher through the former signup route")
    void studentCannotRegisterTeacher() throws Exception {
        mockMvc.perform(post("/register/teacher").with(asStudent()).with(csrf())
                        .param("fullName", "Sneaky Teacher")
                        .param("email", "sneaky.teacher@university.edu")
                        .param("password", "Secret@123")
                        .param("confirmPassword", "Secret@123")
                        .param("role", "TEACHER"))
                .andExpect(status().isNotFound());
        assertThat(userRepository.findByEmail("sneaky.teacher@university.edu")).isEmpty();
    }

    @Test
    @DisplayName("the administration panel reports who attempted and who did not")
    void adminPanelShowsStudentPerformance() throws Exception {
        mockMvc.perform(get("/teacher/admin").with(asTeacher()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Student performance")))
                .andExpect(content().string(containsString("Examinations attempted")))
                .andExpect(content().string(containsString("Not attempted")));
    }

    @Test
    void resetPasswordRevokesTheExistingSession() throws Exception {
        var stale = asStudent();
        authService.resetPassword(student.id(), "ChangedPass123");
        mockMvc.perform(get("/student/dashboard").with(stale))
                .andExpect(redirectedUrl("/login?expired"));
    }

    @Test
    void deletedTeacherCannotKeepUsingAdminPanel() throws Exception {
        var stale = asTeacher();
        userRepository.deleteById(teacher.id());
        mockMvc.perform(get("/teacher/admin").with(stale))
                .andExpect(redirectedUrl("/login?expired"));
    }

    @Test
    void missingRegistrationFieldsReturnInlineErrors() throws Exception {
        mockMvc.perform(post("/register").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Password is required")));
    }
}
