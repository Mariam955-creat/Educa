package com.educa.backend.user.dto;

/** Auteur public (témoignage) : nom, titre, pays, photo — jamais d'email ni de téléphone. */
public record PublicAuthorDto(String fullName, String headline, String country, String photoUrl) {
}
