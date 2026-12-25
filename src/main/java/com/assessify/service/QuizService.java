package com.assessify.service;

import com.assessify.dto.AttemptSummary;
import com.assessify.dto.PageSlice;
import com.assessify.dto.QuizRequest;
import com.assessify.dto.QuizSummary;
import com.assessify.dto.TeacherDashboard;
import com.assessify.enums.QuizStatus;
import com.assessify.exception.BusinessException;
import com.assessify.exception.ResourceNotFoundException;
import com.assessify.exception.UnauthorizedAccessException;
import com.assessify.model.Quiz;
import com.assessify.repository.AttemptRepository;
import com.assessify.repository.QuizRepository;
import com.assessify.util.ValidationUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Examination administration: create, edit, publish, archive and inspect attempts.
 * Every method takes the acting teacher id and re-checks ownership in SQL and in Java.
 */
@Service
public class QuizService {

    private final QuizRepository quizRepository;
    private final AttemptRepository attemptRepository;
    private final QuestionService questionService;

    public QuizService(QuizRepository quizRepository,
                       AttemptRepository attemptRepository,
                       QuestionService questionService) {
        this.quizRepository = quizRepository;
        this.attemptRepository = attemptRepository;
        this.questionService = questionService;
    }

    @Transactional(readOnly = true)
    public List<QuizSummary> listOwned(long teacherId) {
        return quizRepository.findSummariesByTeacher(teacherId);
    }

    @Transactional(readOnly = true)
    public List<QuizSummary> listOwnedByStatus(long teacherId, QuizStatus status) {
        return quizRepository.findSummariesByTeacher(teacherId).stream()
                .filter(summary -> status.name().equals(summary.status()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Quiz requireOwned(long quizId, long teacherId) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> ResourceNotFoundException.of("Examination", quizId));
        if (quiz.teacherId() != teacherId) {
            throw UnauthorizedAccessException.notOwner("examination");
        }
        return quiz;
    }

    // All draft changes and publication must serialize on the same row.
    private Quiz lockOwned(long quizId, long teacherId) {
        Quiz quiz = quizRepository.findByIdForUpdate(quizId)
                .orElseThrow(() -> ResourceNotFoundException.of("Examination", quizId));
        if (quiz.teacherId() != teacherId) {
            throw UnauthorizedAccessException.notOwner("examination");
        }
        return quiz;
    }

    @Transactional
    public long create(long teacherId, QuizRequest request) {
        return quizRepository.insert(teacherId,
                ValidationUtils.trimToEmpty(request.getTitle()),
                ValidationUtils.trimToEmpty(request.getDescription()),
                request.getDurationMinutes(),
                request.getMaxAttempts());
    }

    @Transactional
    public void update(long teacherId, long quizId, QuizRequest request) {
        Quiz quiz = lockOwned(quizId, teacherId);
        if (!quiz.status().isEditable()) {
            throw new BusinessException("Only draft examinations can be edited.");
        }
        quizRepository.update(quizId,
                ValidationUtils.trimToEmpty(request.getTitle()),
                ValidationUtils.trimToEmpty(request.getDescription()),
                request.getDurationMinutes(),
                request.getMaxAttempts());
    }

    /**
     * Publication runs every structural rule against the database, not the UI.
     */
    @Transactional
    public void publish(long teacherId, long quizId) {
        Quiz quiz = lockOwned(quizId, teacherId);
        if (quiz.status() != QuizStatus.DRAFT) {
            throw new BusinessException("Only draft examinations can be published.");
        }
        List<String> problems = questionService.validationProblems(quizId);
        if (!problems.isEmpty()) {
            throw new BusinessException("This examination cannot be published yet: "
                    + String.join(" ", problems));
        }
        quizRepository.updateStatus(quizId, QuizStatus.PUBLISHED);
    }

    @Transactional
    public void archive(long teacherId, long quizId) {
        Quiz quiz = lockOwned(quizId, teacherId);
        if (quiz.status() == QuizStatus.ARCHIVED) {
            throw new BusinessException("This examination is already archived.");
        }
        if (quiz.status() == QuizStatus.DRAFT) {
            throw new BusinessException("Only published examinations can be archived.");
        }
        quizRepository.updateStatus(quizId, QuizStatus.ARCHIVED);
    }

    /**
     * Drafts may be deleted only while no student ever touched them, so history is never lost silently.
     */
    @Transactional
    public void deleteDraft(long teacherId, long quizId) {
        Quiz quiz = lockOwned(quizId, teacherId);
        if (quiz.status() != QuizStatus.DRAFT) {
            throw new BusinessException("Only draft examinations can be deleted. Archive it instead.");
        }
        if (quizRepository.hasAttempts(quizId)) {
            throw new BusinessException("This examination already has attempts and cannot be deleted.");
        }
        quizRepository.deleteDraft(quizId);
    }

    @Transactional(readOnly = true)
    public TeacherDashboard dashboard(long teacherId) {
        List<QuizSummary> quizzes = quizRepository.findSummariesByTeacher(teacherId);
        int published = (int) quizzes.stream().filter(q -> "PUBLISHED".equals(q.status())).count();
        int draft = (int) quizzes.stream().filter(q -> "DRAFT".equals(q.status())).count();
        int archived = (int) quizzes.stream().filter(q -> "ARCHIVED".equals(q.status())).count();
        QuizRepository.AttemptCounts attempts = quizRepository.attemptCountsForTeacher(teacherId);
        return new TeacherDashboard(
                quizzes.size(),
                published,
                draft,
                archived,
                attempts.total(),
                attempts.finalized(),
                quizzes.stream().limit(5).toList(),
                attemptRepository.findRecentForTeacher(teacherId, 6));
    }

    @Transactional(readOnly = true)
    public PageSlice<AttemptSummary> attemptsForQuiz(long teacherId, long quizId, int page, int size) {
        requireOwned(quizId, teacherId);
        int safeSize = Math.min(Math.max(size, 1), 50);
        long total = attemptRepository.countByQuiz(quizId);
        List<AttemptSummary> items = total == 0
                ? List.of()
                : attemptRepository.findSummariesByQuiz(quizId, safeSize, (page - 1) * safeSize);
        return new PageSlice<>(items, page, safeSize, total);
    }

}
