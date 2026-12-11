package com.assessify.service;

import com.assessify.dto.QuizSummary;
import com.assessify.enums.Role;
import com.assessify.repository.QuestionRepository;
import com.assessify.repository.QuizRepository;
import com.assessify.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Landing page statistics")
class PlatformStatsServiceTest {

    @Mock
    private QuizRepository quizRepository;
    @Mock
    private QuestionRepository questionRepository;
    @Mock
    private UserRepository userRepository;

    private static QuizSummary published(String title) {
        return new QuizSummary(1L, title, "Description", "Teacher", 20, 2, "PUBLISHED",
                null, null, 10, BigDecimal.TEN, 0, null);
    }

    @Test
    @DisplayName("the counters combine published exams, questions, teachers and students")
    void countsEveryPublicMetric() {
        PlatformStatsService service = new PlatformStatsService(quizRepository, questionRepository,
                userRepository);
        when(quizRepository.findPublishedSummaries())
                .thenReturn(List.of(published("Computer"), published("Information Technology")));
        when(questionRepository.countAll()).thenReturn(40L);
        when(userRepository.countByRole(Role.TEACHER)).thenReturn(5L);
        when(userRepository.countByRole(Role.STUDENT)).thenReturn(3L);

        assertThat(service.current())
                .isEqualTo(new PlatformStatsService.Stats(2, 40, 5, 3));
    }

    @Test
    @DisplayName("an empty platform reports zeros and never a null")
    void emptyPlatformReportsZeros() {
        PlatformStatsService service = new PlatformStatsService(quizRepository, questionRepository,
                userRepository);
        when(quizRepository.findPublishedSummaries()).thenReturn(List.of());
        when(questionRepository.countAll()).thenReturn(0L);
        when(userRepository.countByRole(Role.TEACHER)).thenReturn(0L);
        when(userRepository.countByRole(Role.STUDENT)).thenReturn(0L);

        assertThat(service.current())
                .isEqualTo(new PlatformStatsService.Stats(0, 0, 0, 0));
    }
}
