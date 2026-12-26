package com.educa.backend.testimonial.dto;

import java.time.Instant;

import com.educa.backend.testimonial.TestimonialAudience;
import com.educa.backend.testimonial.TestimonialStatus;

/** Témoignage vu par l'admin (file de modération). */
public record AdminTestimonialDto(Long id, Long userId, TestimonialAudience audience, String body, int stars,
        String language, boolean hasVideo, TestimonialAuthorDto author, TestimonialStatus status,
        String rejectionReason, boolean featured, int position, Instant createdAt, Instant updatedAt) {
}
