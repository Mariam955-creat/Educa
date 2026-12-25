package com.educa.backend.school.dto;

import java.time.Instant;
import java.util.List;

import com.educa.backend.course.dto.CourseSummaryDto;
import com.educa.backend.course.dto.GradeLevelDto;

/**
 * Cours d'un élève d'école : ceux de son niveau, inclus dans la licence de son école.
 *
 * @param licenseActive  la licence permet d'accéder aux cours maintenant
 * @param licenseEndsAt  fin de la licence en cours ({@code null} si aucune)
 */
public record SchoolCoursesDto(String schoolName, GradeLevelDto gradeLevel, boolean licenseActive,
        Instant licenseEndsAt, List<CourseSummaryDto> courses) {
}
