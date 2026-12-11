package com.assessify.config;

import com.assessify.enums.Role;
import com.assessify.exception.BusinessException;
import com.assessify.repository.UserRepository;
import com.assessify.service.AuthService;
import com.assessify.util.ValidationUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Creates the first teacher account in production from environment variables
 * (ASSESSIFY_BOOTSTRAP_TEACHER_EMAIL / ASSESSIFY_BOOTSTRAP_TEACHER_PASSWORD / ASSESSIFY_BOOTSTRAP_TEACHER_NAME).
 *
 * <p>Nothing is created when the variables are absent, and the password is never logged.</p>
 */
@Component
@Profile("prod")
public class ProductionTeacherProvisioner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProductionTeacherProvisioner.class);

    private final AuthService authService;
    private final UserRepository userRepository;
    private final String email;
    private final String password;
    private final String fullName;

    public ProductionTeacherProvisioner(AuthService authService,
                                        UserRepository userRepository,
                                        @Value("${ASSESSIFY_BOOTSTRAP_TEACHER_EMAIL:}") String email,
                                        @Value("${ASSESSIFY_BOOTSTRAP_TEACHER_PASSWORD:}") String password,
                                        @Value("${ASSESSIFY_BOOTSTRAP_TEACHER_NAME:Administrator}") String fullName) {
        this.authService = authService;
        this.userRepository = userRepository;
        this.email = email;
        this.password = password;
        this.fullName = fullName;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            log.info("Teacher bootstrap variables are not set; no teacher account was provisioned");
            return;
        }
        String normalized = ValidationUtils.normalizeEmail(email);
        if (userRepository.existsByEmail(normalized)) {
            log.info("Bootstrap teacher account already exists; nothing to do");
            return;
        }
        try {
            authService.createAccount(fullName, normalized, password, Role.TEACHER);
            log.info("Bootstrap teacher account provisioned");
        } catch (BusinessException ex) {
            log.warn("Teacher bootstrap skipped: {}", ex.getMessage());
        }
    }
}
