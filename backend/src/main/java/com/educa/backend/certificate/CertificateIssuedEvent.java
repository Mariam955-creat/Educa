package com.educa.backend.certificate;

/** Publié quand un certificat est délivré (écouté par exemple par le module {@code testimonial}). */
public record CertificateIssuedEvent(Long userId, Long courseId) {
}
