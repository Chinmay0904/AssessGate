package com.assessify.support;

import com.assessify.enums.Role;
import com.assessify.model.User;
import com.assessify.repository.AnswerOptionRepository;
import com.assessify.repository.AttemptAnswerRepository;
import com.assessify.repository.AttemptRepository;
import com.assessify.repository.QuestionRepository;
import com.assessify.repository.QuizRepository;
import com.assessify.repository.UserRepository;
import com.assessify.security.AppUserDetails;
import com.assessify.service.AttemptService;
import com.assessify.service.AuthService;
import com.assessify.service.GradingService;
import com.assessify.service.QuestionService;
import com.assessify.service.QuizService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

/**
 * Runs against a real PostgreSQL database (see application-test.yml). Each test is wrapped in a
 * transaction that is rolled back, so suites do not leak state into each other.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class IntegrationTestBase {

    protected static final String DEFAULT_PASSWORD = "Secret@123";

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected JdbcTemplate jdbcTemplate;
    @Autowired
    protected AuthService authService;
    @Autowired
    protected QuizService quizService;
    @Autowired
    protected QuestionService questionService;
    @Autowired
    protected GradingService gradingService;
    @Autowired
    protected AttemptService attemptService;
    @Autowired
    protected UserRepository userRepository;
    @Autowired
    protected QuizRepository quizRepository;
    @Autowired
    protected QuestionRepository questionRepository;
    @Autowired
    protected AnswerOptionRepository answerOptionRepository;
    @Autowired
    protected AttemptRepository attemptRepository;
    @Autowired
    protected AttemptAnswerRepository attemptAnswerRepository;

    protected User teacher;
    protected User student;

    @BeforeEach
    void createBaselineAccounts() {
        teacher = authService.createAccount("Dr. Meera Raghavan", "teacher." + uniqueSuffix() + "@assessify.test",
                DEFAULT_PASSWORD, Role.TEACHER);
        student = authService.createAccount("Aarav Sharma", "student." + uniqueSuffix() + "@assessify.test",
                DEFAULT_PASSWORD, Role.STUDENT);
    }

    protected String uniqueSuffix() {
        return Long.toString(System.nanoTime());
    }

    protected RequestPostProcessor asTeacher() {
        return user(new AppUserDetails(userRepository.findById(teacher.id()).orElseThrow()));
    }

    protected RequestPostProcessor asTeacher(User other) {
        return user(new AppUserDetails(userRepository.findById(other.id()).orElseThrow()));
    }

    protected RequestPostProcessor asStudent() {
        return user(new AppUserDetails(userRepository.findById(student.id()).orElseThrow()));
    }

    protected RequestPostProcessor asStudent(User other) {
        return user(new AppUserDetails(userRepository.findById(other.id()).orElseThrow()));
    }

    protected User newStudent(String label) {
        return authService.createAccount(label + " Student", label + "." + uniqueSuffix() + "@assessify.test",
                DEFAULT_PASSWORD, Role.STUDENT);
    }

    protected User newTeacher(String label) {
        return authService.createAccount(label + " Teacher", label + "." + uniqueSuffix() + "@assessify.test",
                DEFAULT_PASSWORD, Role.TEACHER);
    }

    protected long newQuiz(long teacherId, String title, int durationMinutes, int maxAttempts) {
        return quizRepository.insert(teacherId, title, "Integration test examination", durationMinutes, maxAttempts);
    }

    /**
     * Inserts a question with four options; {@code correctPosition} is 1..4.
     */
    protected long addQuestion(long quizId, int position, String text, String points, int correctPosition) {
        long questionId = questionRepository.insert(quizId, text, position, new BigDecimal(points));
        for (int i = 1; i <= 4; i++) {
            answerOptionRepository.insert(questionId, "Option " + i + " for question " + position, i,
                    i == correctPosition);
        }
        return questionId;
    }

    protected void publish(long quizId) {
        quizRepository.updateStatus(quizId, com.assessify.enums.QuizStatus.PUBLISHED);
    }

    protected long optionId(long questionId, int position) {
        return answerOptionRepository.findByQuestionId(questionId).stream()
                .filter(option -> option.position() == position)
                .findFirst()
                .orElseThrow()
                .id();
    }

    protected List<Long> questionIds(long quizId) {
        return questionRepository.orderedIds(quizId);
    }
}
