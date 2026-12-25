package com.educa.backend.user.dto;

/** Compte d'élève vu par le module school : nom, identifiant, mot de passe provisoire pas encore changé, état. */
public record ManagedAccountDto(Long id, String fullName, String username, boolean mustChangePassword,
        boolean enabled) {
}
