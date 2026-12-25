package com.educa.backend.school.dto;

import java.util.List;

import com.educa.backend.course.dto.GradeLevelDto;

/**
 * Tableau de bord du gestionnaire (élèves actifs uniquement).
 *
 * @param signedIn        élèves ayant remplacé leur mot de passe provisoire (déjà connectés)
 * @param averageProgress progression moyenne des inscriptions, en %
 */
public record SchoolDashboardDto(long students, long signedIn, long enrollments, long completed, long certificates,
        int averageProgress, List<LevelStats> levels, List<CourseStats> courses) {

    public record LevelStats(GradeLevelDto level, long students, long enrollments, int averageProgress,
            long certificates) {
    }

    public record CourseStats(Long courseId, String slug, String title, long enrollments, int averageProgress,
            long certificates) {
    }
}
