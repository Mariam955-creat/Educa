package com.educa.backend.testimonial.dto;

/** Auteur affiché, lu au moment de l'affichage : jamais d'email ni de téléphone. */
public record TestimonialAuthorDto(String fullName, String headline, String country, String photoUrl,
        String schoolName) {
}
