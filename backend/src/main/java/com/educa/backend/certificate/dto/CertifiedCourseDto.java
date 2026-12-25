package com.educa.backend.certificate.dto;

/** Certificat obtenu : par qui, pour quel cours (suivi d'une école). */
public record CertifiedCourseDto(Long userId, Long courseId) {
}
