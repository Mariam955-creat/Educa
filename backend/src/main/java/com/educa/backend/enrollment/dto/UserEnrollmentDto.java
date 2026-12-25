package com.educa.backend.enrollment.dto;

import java.time.Instant;

/**
 * Inscription d'un utilisateur vue par un autre module (suivi d'une école, part des formateurs).
 *
 * @param progressPercent contenus terminés / contenus du cours
 * @param viaSchool       inscription obtenue grâce à la licence d'une école
 */
public record UserEnrollmentDto(Long userId, Long courseId, int progressPercent, boolean completed,
        boolean viaSchool, Instant enrolledAt) {
}
