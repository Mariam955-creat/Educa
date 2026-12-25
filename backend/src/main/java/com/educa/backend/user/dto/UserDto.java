package com.educa.backend.user.dto;

import java.util.Set;

/** Profil de l'utilisateur connecté (lui seul le reçoit : il contient son téléphone). */
public record UserDto(
        Long id,
        String email,
        String fullName,
        String preferredLanguage,
        Set<String> roles,
        String headline,
        String bio,
        String country,
        String phone,
        /** URL de la photo de profil, {@code null} si aucune. */
        String photoUrl,
        boolean profilePublic,
        boolean emailNotifications,
        /** Identifiant d'un compte élève ({@code null} sinon) ; son email est alors technique. */
        String username,
        /** Mot de passe provisoire à changer avant de continuer. */
        boolean mustChangePassword) {
}
