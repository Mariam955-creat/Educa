package com.educa.backend.school.dto;

import jakarta.validation.constraints.Size;

/** Modification d'un élève : seuls les champs renseignés changent ; le matricule (identifiant) est figé. */
public record UpdateStudentRequest(@Size(min = 1, max = 150) String fullName, Long gradeLevelId, Boolean active,
        Boolean suspended, @Size(max = 300) String suspensionReason) {
}
