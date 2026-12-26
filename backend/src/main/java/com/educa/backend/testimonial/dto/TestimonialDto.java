package com.educa.backend.testimonial.dto;

import java.time.Instant;

import com.educa.backend.testimonial.TestimonialAudience;

/** Témoignage publié (affichage public). {@code publishedAt} : date de la validation. */
public record TestimonialDto(Long id, TestimonialAudience audience, String body, int stars, String language,
        boolean hasVideo, TestimonialAuthorDto author, Instant publishedAt) {
}
