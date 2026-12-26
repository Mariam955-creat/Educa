package com.educa.backend.testimonial.dto;

import java.time.Instant;
import java.util.List;

import com.educa.backend.testimonial.TestimonialAudience;
import com.educa.backend.testimonial.TestimonialStatus;

/**
 * « Mon témoignage » : profils auxquels le compte a droit (vide = pas encore éligible) et témoignage actuel
 * ({@code null} s'il n'en a pas).
 */
public record MyTestimonialDto(List<TestimonialAudience> allowedAudiences, Mine testimonial) {

    public record Mine(Long id, TestimonialAudience audience, String body, int stars, String language,
            boolean hasVideo, TestimonialStatus status, String rejectionReason, Instant updatedAt) {
    }
}
