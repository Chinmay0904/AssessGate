package com.assessify.service;

import com.assessify.dto.RegistrationRequest;
import com.assessify.enums.Role;
import com.assessify.exception.BusinessException;
import com.assessify.model.User;
import com.assessify.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Authentication and provisioning")
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder);
    }

    private static RegistrationRequest registration(String email, String password) {
        RegistrationRequest request = new RegistrationRequest();
        request.setFullName("Aarav Sharma");
        request.setEmail(email);
        request.setPassword(password);
        request.setConfirmPassword(password);
        return request;
    }

    private User storedUser(long id, String email, Role role) {
        return new User(id, "Aarav Sharma", email, "$2a$04$hash", role, true,
                OffsetDateTime.now(), OffsetDateTime.now());
    }

    @Test
    @DisplayName("registration lower cases and trims the email before storing it")
    void normalizesEmailOnRegistration() {
        when(userRepository.existsByEmail("aarav@university.edu")).thenReturn(false);
        when(userRepository.insert(eq("Aarav Sharma"), eq("aarav@university.edu"), anyString(), eq(Role.STUDENT)))
                .thenReturn(1L);
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(storedUser(1L, "aarav@university.edu", Role.STUDENT)));

        authService.registerStudent(registration("  Aarav@University.edu  ", "Secret@123"));

        verify(userRepository).insert(eq("Aarav Sharma"), eq("aarav@university.edu"), anyString(), eq(Role.STUDENT));
    }

    @Test
    @DisplayName("passwords are stored as BCrypt hashes, never as plain text")
    void storesBcryptHash() {
        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        when(userRepository.insert(anyString(), anyString(), anyString(), any())).thenReturn(2L);
        when(userRepository.findById(2L))
                .thenReturn(Optional.of(storedUser(2L, "student@university.edu", Role.STUDENT)));

        authService.registerStudent(registration("student@university.edu", "Secret@123"));

        ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
        verify(userRepository).insert(anyString(), anyString(), hashCaptor.capture(), any());
        String hash = hashCaptor.getValue();

        assertThat(hash).isNotEqualTo("Secret@123");
        assertThat(hash).startsWith("$2");
        assertThat(passwordEncoder.matches("Secret@123", hash)).isTrue();
    }

    @Test
    @DisplayName("public registration always creates a STUDENT account")
    void registrationAlwaysCreatesStudent() {
        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        when(userRepository.insert(anyString(), anyString(), anyString(), any())).thenReturn(3L);
        when(userRepository.findById(3L))
                .thenReturn(Optional.of(storedUser(3L, "student@university.edu", Role.STUDENT)));

        User created = authService.registerStudent(registration("student@university.edu", "Secret@123"));

        assertThat(created.role()).isEqualTo(Role.STUDENT);
        verify(userRepository).insert(anyString(), anyString(), anyString(), eq(Role.STUDENT));
    }

    @Test
    @DisplayName("a duplicate email is rejected")
    void duplicateEmailRejected() {
        when(userRepository.existsByEmail("aarav@university.edu")).thenReturn(true);

        assertThatThrownBy(() -> authService.registerStudent(registration("aarav@university.edu", "Secret@123")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already exists");
        verify(userRepository, never()).insert(anyString(), anyString(), anyString(), any());
    }

    @Test
    @DisplayName("mismatched password confirmation is rejected")
    void mismatchedConfirmationRejected() {
        RegistrationRequest request = registration("aarav@university.edu", "Secret@123");
        request.setConfirmPassword("Different@123");

        assertThatThrownBy(() -> authService.registerStudent(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("do not match");
    }

    @Test
    @DisplayName("a password shorter than eight characters is rejected")
    void shortPasswordRejected() {
        assertThatThrownBy(() -> authService.createAccount("Aarav Sharma", "aarav@university.edu", "short", Role.STUDENT))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("at least 8 characters");
    }

    @Test
    @DisplayName("an invalid email is rejected by the provisioning path")
    void invalidEmailRejected() {
        assertThatThrownBy(() -> authService.createAccount("Aarav Sharma", "not-an-email", "Secret@123", Role.STUDENT))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("valid email");
    }

    @Test
    @DisplayName("teacher provisioning assigns the TEACHER role explicitly")
    void teacherProvisioningSetsTeacherRole() {
        when(userRepository.existsByEmail("teacher@university.edu")).thenReturn(false);
        when(userRepository.insert(anyString(), anyString(), anyString(), any())).thenReturn(9L);
        when(userRepository.findById(9L))
                .thenReturn(Optional.of(storedUser(9L, "teacher@university.edu", Role.TEACHER)));

        User created = authService.createAccount("Meera Raghavan", "teacher@university.edu", "Teacher@123", Role.TEACHER);

        assertThat(created.role()).isEqualTo(Role.TEACHER);
        verify(userRepository).insert(anyString(), anyString(), anyString(), eq(Role.TEACHER));
    }
}
