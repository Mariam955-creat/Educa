package com.educa.backend.school.dto;

import java.time.Instant;

import com.educa.backend.course.dto.GradeLevelDto;

/**
 * Élève vu par le gestionnaire.
 *
 * @param username        identifiant de connexion (« CODE-MATRICULE »)
 * @param passwordPending le mot de passe provisoire n'a pas encore été changé (pas encore de première connexion)
 * @param courses         cours suivis
 * @param averageProgress progression moyenne sur ces cours, en %
 * @param certificates    certificats obtenus
 */
public record StudentDto(Long id, String fullName, String username, String matricule, GradeLevelDto gradeLevel,
        boolean active, boolean passwordPending, Instant createdAt, int courses, int averageProgress,
        int certificates, boolean suspended, String suspensionReason, Instant suspendedAt) {
}
