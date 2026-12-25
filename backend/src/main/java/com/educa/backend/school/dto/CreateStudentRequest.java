package com.educa.backend.school.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Nouvel élève ; sans matricule, l'école reçoit un numéro attribué automatiquement. */
public record CreateStudentRequest(
        @NotBlank @Size(max = 150) String fullName,
        @NotNull Long gradeLevelId,
        @Pattern(regexp = "[A-Za-z0-9]{1,20}", message = "1 à 20 lettres ou chiffres") String matricule) {
}
