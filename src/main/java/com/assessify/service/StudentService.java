package com.assessify.service;

import com.assessify.dto.AttemptSummary;
import com.assessify.dto.QuizSummary;
import com.assessify.dto.StudentDashboard;
import com.assessify.exception.ResourceNotFoundException;
import com.assessify.model.Quiz;
import com.assessify.repository.AttemptRepository;
import com.assessify.repository.QuizRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Read-only student browsing. Unpublished and archived examinations are never returned here.
 */
@Service
public class StudentService {

    private final QuizRepository quizRepository;
    private final AttemptRepository attemptRepository;

    public StudentService(QuizRepository quizRepository, AttemptRepository attemptRepository) {
        this.quizRepository = quizRepository;
        this.attemptRepository = attemptRepository;
    }

    @Transactional(readOnly = true)
    public List<QuizSummary> availableExams(long studentId) {
        return quizRepository.findPublishedForStudent(studentId);
    }

    @Transactional(readOnly = true)
    public List<AttemptSummary> results(long studentId) {
        return attemptRepository.findRecentByStudent(studentId, null);
    }

    @Transactional(readOnly = true)
    public StudentDashboard dashboard(long studentId) {
        return new StudentDashboard(
                quizRepository.findPublishedForStudent(studentId).stream()
                        .filter(exam -> exam.attemptable() || exam.activeAttemptId() != null).toList(),
                attemptRepository.findActiveSummariesByStudent(studentId),
                attemptRepository.findRecentByStudent(studentId, 5));
    }

    /**
     * Loads a quiz for a student. Drafts and archives are reported as missing rather than forbidden,
     * so their existence is not leaked.
     */
    @Transactional(readOnly = true)
    public Quiz requirePublished(long quizId) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> ResourceNotFoundException.of("Examination", quizId));
        if (!quiz.status().isAttemptable()) {
            throw ResourceNotFoundException.of("Examination", quizId);
        }
        return quiz;
    }

    @Transactional(readOnly = true)
    public QuizSummary summaryForStudent(long quizId, long studentId) {
        return quizRepository.findPublishedForStudent(studentId).stream()
                .filter(summary -> summary.id() == quizId)
                .findFirst()
                .orElseThrow(() -> ResourceNotFoundException.of("Examination", quizId));
    }
}
