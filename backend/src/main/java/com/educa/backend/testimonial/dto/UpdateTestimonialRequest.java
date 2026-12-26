package com.educa.backend.testimonial.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Mise en avant et ordre (admin) : seuls les champs renseignés changent. */
public record UpdateTestimonialRequest(Boolean featured, @Min(0) @Max(10000) Integer position) {
}
