package com.educa.backend.school.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Passation : email du compte qui devient gestionnaire, mot de passe du gestionnaire actuel pour confirmer. */
public record HandoverRequest(@NotBlank @Email String email, @NotBlank String password) {
}
