package com.educa.backend.school.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Fiche PDF des identifiants : le navigateur renvoie les mots de passe provisoires qu'il vient de recevoir (le
 * serveur ne les garde pas) ; nom, identifiant et niveau sont relus en base, pour des élèves de l'école uniquement.
 */
public record CredentialsPdfRequest(@NotEmpty @Size(max = 2000) List<@Valid Entry> students) {

    public record Entry(@NotNull Long id, @NotBlank @Size(max = 64) String password) {
    }
}
