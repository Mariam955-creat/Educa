package com.educa.backend.testimonial.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Refus ou retrait d'un témoignage : motif obligatoire, envoyé à son auteur. */
public record RejectTestimonialRequest(@NotBlank @Size(max = 500) String reason) {
}
