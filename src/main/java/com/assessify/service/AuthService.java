package com.assessify.service;

import com.assessify.dto.RegistrationRequest;
import com.assessify.enums.Role;
import com.assessify.exception.BusinessException;
import com.assessify.exception.ResourceNotFoundException;
import com.assessify.model.User;
import com.assessify.repository.UserRepository;
import com.assessify.util.ValidationUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Account creation. Public registration is hard-wired to the STUDENT role; teacher accounts can only be
 * created through the controlled provisioning path.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User registerStudent(RegistrationRequest request) {
        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new BusinessException("Passwords do not match.");
        }
        return createAccount(
                request.getFullName(),
                request.getEmail(),
                request.getPassword(),
                Role.STUDENT);
    }

    /**
     * Controlled provisioning used by the development seed and by an administrator supplied
     * bootstrap account. The role is explicit here and never read from user input.
     */
    @Transactional
    public User createAccount(String fullName, String email, String rawPassword, Role role) {
        String normalizedEmail = ValidationUtils.normalizeEmail(email);
        if (role == null) {
            throw new BusinessException("Choose a role for the account.");
        }
        String safeName = ValidationUtils.trimToEmpty(fullName);

        if (safeName.length() < 2) {
            throw new BusinessException("Full name must be at least 2 characters.");
        }
        if (!normalizedEmail.contains("@") || normalizedEmail.length() < 5) {
            throw new BusinessException("Enter a valid email address.");
        }
        if (rawPassword == null || rawPassword.length() < 8) {
            throw new BusinessException("Password must be at least 8 characters.");
        }
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new BusinessException("An account with this email already exists.");
        }

        long id;
        try {
            id = userRepository.insert(safeName, normalizedEmail, passwordEncoder.encode(rawPassword), role);
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            throw new BusinessException("An account with this email already exists.");
        }
        return userRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Account", id));
    }

    /**
     * Password reset performed from the administration panel. The new password is hashed exactly like a
     * registration, so the account can sign in with it immediately.
     */
    @Transactional
    public void resetPassword(long userId, String rawPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ResourceNotFoundException.of("Account", userId));
        if (rawPassword == null || rawPassword.length() < 8 || rawPassword.length() > 72) {
            throw new BusinessException("Password must be between 8 and 72 characters.");
        }
        if (!rawPassword.matches("^(?=.*[A-Za-z])(?=.*\\d).+$")) {
            throw new BusinessException("Password must contain at least one letter and one number.");
        }
        userRepository.updatePassword(user.id(), passwordEncoder.encode(rawPassword));
    }

    @Transactional(readOnly = true)
    public User findByEmail(String email) {
        return userRepository.findByEmail(ValidationUtils.normalizeEmail(email))
                .orElseThrow(() -> ResourceNotFoundException.of("Account", 0));
    }
}
