package com.educa.backend.user.dto;

import jakarta.validation.constraints.NotBlank;

/** Clôture de son propre compte : le mot de passe est redemandé. */
public record CloseAccountRequest(@NotBlank String password) {
}
