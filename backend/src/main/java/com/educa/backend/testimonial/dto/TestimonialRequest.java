package com.educa.backend.testimonial.dto;

import com.educa.backend.testimonial.TestimonialAudience;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Dépôt ou modification de mon témoignage ; le consentement à la publication est obligatoire. */
public record TestimonialRequest(
        @NotNull TestimonialAudience audience,
        @NotNull @Size(min = 30, max = 600, message = "30 à 600 caractères") String body,
        @NotNull @Min(1) @Max(5) Integer stars,
        @NotNull @Pattern(regexp = "fr|en|de|nl", message = "Langue inconnue") String language,
        @AssertTrue(message = "Le consentement à la publication est obligatoire") boolean consent) {
}
