package com.educa.backend.user.dto;

import java.time.Instant;

/**
 * Page de profil public d'un membre : jamais d'email, de téléphone ni de pays.
 *
 * @param instructor le membre est formateur (ses cours publiés sont affichés)
 * @param visible    les autres membres voient ce profil ({@code false} : seule la personne elle-même le consulte)
 */
public record MemberProfileDto(Long id, String fullName, String headline, String bio, String photoUrl,
        boolean instructor, Instant memberSince, boolean visible) {
}
