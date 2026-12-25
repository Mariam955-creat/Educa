package com.educa.backend.user.dto;

import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        /** Email, ou identifiant d'un compte élève (« CODE-MATRICULE »). */
        @NotBlank @Size(max = 255) String email,
        @NotBlank String password) {
}
