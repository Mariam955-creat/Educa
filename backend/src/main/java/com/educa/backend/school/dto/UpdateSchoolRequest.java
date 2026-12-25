package com.educa.backend.school.dto;

import com.educa.backend.school.SchoolStatus;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/** Modification d'une école : seuls les champs renseignés changent ; le code est figé (identifiants des élèves). */
public record UpdateSchoolRequest(
        @Size(min = 1, max = 200) String name,
        @Size(max = 100) String city,
        @Size(max = 100) String country,
        @Email @Size(max = 255) String contactEmail,
        @Size(max = 40) String phone,
        SchoolStatus status) {
}
