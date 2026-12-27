package com.educa.backend.quiz.dto;

import java.math.BigDecimal;
import java.util.List;

public record CourseGradeDto(
        Long courseId,
        int progressPercent,
        boolean finalExamUnlocked,
        BigDecimal controlsAverage,
        List<ControlScoreDto> controls,
        BigDecimal finalExamBestScore,
        BigDecimal finalGrade,
        int passThreshold,
        Long certificateId) {

    /**
     * Score d'un test intermédiaire (contrôle de chapitre ou test de leçon) ; {@code passed} = validé : réussi, ou
     * toutes ses tentatives utilisées.
     */
    public record ControlScoreDto(
            Long quizId,
            Long chapterId,
            Long contentId,
            String type,
            BigDecimal bestScore,
            long attempts,
            boolean passed) {
    }
}
