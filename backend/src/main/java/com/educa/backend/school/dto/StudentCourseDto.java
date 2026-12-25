package com.educa.backend.school.dto;

import java.time.Instant;

/** Cours suivi par un élève : progression, terminé, certificat obtenu. */
public record StudentCourseDto(Long courseId, String slug, String title, int progressPercent, boolean completed,
        boolean certified, Instant enrolledAt) {
}
