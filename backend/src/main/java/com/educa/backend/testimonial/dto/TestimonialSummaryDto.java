package com.educa.backend.testimonial.dto;

/** Note moyenne et nombre de témoignages publiés ({@code average} nul s'il n'y en a aucun). */
public record TestimonialSummaryDto(Double average, long count) {
}
