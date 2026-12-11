package com.assessify.config;

import com.assessify.enums.QuizStatus;
import com.assessify.enums.Role;
import com.assessify.model.User;
import com.assessify.repository.AnswerOptionRepository;
import com.assessify.repository.QuestionRepository;
import com.assessify.repository.QuizRepository;
import com.assessify.repository.UserRepository;
import com.assessify.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Development demo seeder")
class DataSeederTest {

    @Mock
    private AuthService authService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private QuizRepository quizRepository;
    @Mock
    private QuestionRepository questionRepository;
    @Mock
    private AnswerOptionRepository answerOptionRepository;

    private DataSeeder seeder;

    @BeforeEach
    void setUp() {
        seeder = new DataSeeder(authService, userRepository, quizRepository, questionRepository,
                answerOptionRepository);
    }

    @Test
    @DisplayName("an empty database receives four teachers, one student and four published examinations")
    void seedsAccountsAndExaminations() {
        AtomicLong ids = new AtomicLong(1);
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(authService.createAccount(anyString(), anyString(), anyString(), any(Role.class)))
                .thenAnswer(invocation -> new User(ids.getAndIncrement(), invocation.getArgument(0),
                        invocation.getArgument(1), "hash", invocation.getArgument(3), true,
                        OffsetDateTime.now(), OffsetDateTime.now()));
        when(quizRepository.findIdByTeacherAndTitle(anyLong(), anyString())).thenReturn(Optional.empty());
        when(quizRepository.insert(anyLong(), anyString(), anyString(), anyInt(), anyInt())).thenReturn(101L);
        when(questionRepository.insert(anyLong(), anyString(), anyInt(), any(BigDecimal.class)))
                .thenReturn(201L);

        seeder.run(null);

        verify(authService, times(4)).createAccount(anyString(), anyString(), eq("Teacher@123"),
                eq(Role.TEACHER));
        verify(authService, times(1)).createAccount(anyString(), anyString(), eq("Student@123"),
                eq(Role.STUDENT));
        verify(quizRepository, times(4)).insert(anyLong(), anyString(), anyString(), anyInt(), anyInt());
        verify(questionRepository, times(40)).insert(anyLong(), anyString(), anyInt(), any(BigDecimal.class));
        verify(answerOptionRepository, times(160)).insert(anyLong(), anyString(), anyInt(), anyBoolean());
        verify(quizRepository, times(4)).updateStatus(anyLong(), eq(QuizStatus.PUBLISHED));
    }

    @Test
    @DisplayName("a second run inserts nothing because every account and examination already exists")
    void secondRunIsIdempotent() {
        when(userRepository.findByEmail(anyString())).thenAnswer(invocation -> Optional.of(
                new User(1L, "Existing Account", invocation.getArgument(0), "hash", Role.TEACHER, true,
                        OffsetDateTime.now(), OffsetDateTime.now())));
        when(quizRepository.findIdByTeacherAndTitle(anyLong(), anyString())).thenReturn(Optional.of(9L));

        seeder.run(null);

        verify(authService, never()).createAccount(anyString(), anyString(), anyString(), any(Role.class));
        verify(quizRepository, never()).insert(anyLong(), anyString(), anyString(), anyInt(), anyInt());
        verify(questionRepository, never()).insert(anyLong(), anyString(), anyInt(), any(BigDecimal.class));
        verify(answerOptionRepository, never()).insert(anyLong(), anyString(), anyInt(), anyBoolean());
        verify(quizRepository, never()).updateStatus(anyLong(), any(QuizStatus.class));
    }
}
