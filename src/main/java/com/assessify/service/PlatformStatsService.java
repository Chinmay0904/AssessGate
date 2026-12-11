package com.assessify.service;

import com.assessify.enums.Role;
import com.assessify.repository.QuestionRepository;
import com.assessify.repository.QuizRepository;
import com.assessify.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only counters for the public landing page. Only published examinations are counted, so the
 * marketing page never reveals drafts.
 */
@Service
public class PlatformStatsService {

    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final UserRepository userRepository;

    public PlatformStatsService(QuizRepository quizRepository,
                                QuestionRepository questionRepository,
                                UserRepository userRepository) {
        this.quizRepository = quizRepository;
        this.questionRepository = questionRepository;
        this.userRepository = userRepository;
    }

    public record Stats(long publishedExams, long questions, long teachers, long students) {
    }

    @Transactional(readOnly = true)
    public Stats current() {
        return new Stats(
                quizRepository.findPublishedSummaries().size(),
                questionRepository.countAll(),
                userRepository.countByRole(Role.TEACHER),
                userRepository.countByRole(Role.STUDENT));
    }
}
