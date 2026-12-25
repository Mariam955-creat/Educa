package com.educa.backend.school.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/** Désignation du gestionnaire d'une école par l'administration : email d'un compte existant. */
public record SchoolManagerRequest(@NotBlank @Email String email) {
}
