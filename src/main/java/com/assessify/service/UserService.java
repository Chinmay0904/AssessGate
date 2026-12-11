package com.assessify.service;

import com.assessify.dto.PasswordChangeRequest;
import com.assessify.dto.ProfileUpdateRequest;
import com.assessify.exception.BusinessException;
import com.assessify.exception.ResourceNotFoundException;
import com.assessify.model.User;
import com.assessify.repository.UserRepository;
import com.assessify.util.ValidationUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Profile reads and updates for the signed in account.
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public User require(long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> ResourceNotFoundException.of("Account", userId));
    }

    @Transactional
    public User updateProfile(long userId, ProfileUpdateRequest request) {
        User current = require(userId);
        String normalizedEmail = ValidationUtils.normalizeEmail(request.getEmail());

        userRepository.findByEmail(normalizedEmail).ifPresent(other -> {
            if (other.id() != current.id()) {
                throw new BusinessException("That email address is already in use.");
            }
        });

        userRepository.updateProfile(userId, ValidationUtils.trimToEmpty(request.getFullName()), normalizedEmail);
        return require(userId);
    }

    @Transactional
    public void changePassword(long userId, PasswordChangeRequest request) {
        User current = require(userId);
        if (!passwordEncoder.matches(request.getCurrentPassword(), current.passwordHash())) {
            throw new BusinessException("Your current password is incorrect.");
        }
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BusinessException("The new passwords do not match.");
        }
        if (passwordEncoder.matches(request.getNewPassword(), current.passwordHash())) {
            throw new BusinessException("Choose a password you have not used before.");
        }
        userRepository.updatePassword(userId, passwordEncoder.encode(request.getNewPassword()));
    }
}
