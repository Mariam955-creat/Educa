package com.educa.backend.course.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Création d'un niveau scolaire : code en majuscules et chiffres (ex. {@code TLE}, {@code BTS1}). */
public record GradeLevelRequest(
        @NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9]+", message = "lettres et chiffres uniquement") String code,
        @NotBlank @Size(max = 100) String name,
        Integer position) {
}
