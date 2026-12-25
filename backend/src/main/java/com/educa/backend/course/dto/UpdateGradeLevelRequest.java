package com.educa.backend.course.dto;

import jakarta.validation.constraints.Size;

/** Modification d'un niveau scolaire : seuls les champs renseignés changent (le code est figé). */
public record UpdateGradeLevelRequest(@Size(min = 1, max = 100) String name, Integer position, Boolean active) {
}
