package com.educa.backend.school.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Création d'une école ; le code (2 à 10 lettres ou chiffres) préfixe les identifiants de ses élèves. */
public record SchoolRequest(
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9]{2,10}", message = "2 à 10 lettres ou chiffres") String code,
        @Size(max = 100) String city,
        @Size(max = 100) String country,
        @Email @Size(max = 255) String contactEmail,
        @Size(max = 40) String phone) {
}
