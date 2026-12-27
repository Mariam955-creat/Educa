package com.educa.backend.quiz;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.enrollment.EnrollmentService;

/**
 * Règle de déverrouillage de l'examen final : 100 % de progression (toutes les leçons lues) ET tous les tests
 * intermédiaires validés (contrôles de chapitre et tests de leçon).
 * Service dédié pour éviter un cycle {@code QuizService} ⇄ {@code QuizAttemptService}.
 */
@Service
public class QuizUnlockService {

    private static final List<QuizType> INTERMEDIATE = List.of(QuizType.CONTROL, QuizType.LESSON_TEST);

    private final QuizRepository quizRepository;
    private final QuizAttemptRepository attemptRepository;
    private final EnrollmentService enrollmentService;

    public QuizUnlockService(QuizRepository quizRepository, QuizAttemptRepository attemptRepository,
                             EnrollmentService enrollmentService) {
        this.quizRepository = quizRepository;
        this.attemptRepository = attemptRepository;
        this.enrollmentService = enrollmentService;
    }

    /**
     * Examen final débloqué quand toutes les leçons sont lues et tous les tests intermédiaires (contrôles de chapitre
     * et tests de leçon) validés — décision D2, {@code docs/10-structure-des-cours.md}.
     */
    @Transactional(readOnly = true)
    public boolean isFinalExamUnlocked(Long userId, Long courseId) {
        return enrollmentService.contentsFullyCompleted(userId, courseId)
                && quizRepository.findByCourseIdAndTypeInOrderByIdAsc(courseId, INTERMEDIATE).stream()
                        .allMatch(quiz -> isValidated(userId, quiz));
    }

    /**
     * Test intermédiaire validé : réussi (meilleur score ≥ seuil du quiz), ou toutes ses tentatives utilisées —
     * un apprenant n'est jamais bloqué, le score obtenu compte de toute façon dans la note.
     */
    public boolean isValidated(Long userId, Quiz quiz) {
        List<QuizAttempt> attempts = attemptRepository.findByUserIdAndQuizIdOrderBySubmittedAtDesc(userId, quiz.getId());
        BigDecimal threshold = BigDecimal.valueOf(quiz.getPassThreshold());
        boolean passed = attempts.stream().anyMatch(a -> a.getScore() != null && a.getScore().compareTo(threshold) >= 0);
        boolean exhausted = quiz.getMaxAttempts() != null && attempts.size() >= quiz.getMaxAttempts();
        return passed || exhausted;
    }
}
