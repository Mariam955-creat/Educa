package com.educa.backend.course.dto;

import java.util.List;

/**
 * Ouverture d'un cours aux licences école.
 *
 * @param schoolEligible le formateur ouvre le cours aux écoles
 * @param confirmed      l'administration a confirmé l'ouverture et les niveaux (le cours est alors proposé aux élèves)
 * @param gradeLevels    niveaux scolaires proposés (ou confirmés)
 */
public record CourseSchoolAccessDto(
        Long courseId,
        String slug,
        String title,
        String instructorName,
        boolean schoolEligible,
        boolean confirmed,
        List<GradeLevelDto> gradeLevels) {
}
