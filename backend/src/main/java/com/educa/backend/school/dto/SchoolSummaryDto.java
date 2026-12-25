package com.educa.backend.school.dto;

import java.time.Instant;

import com.educa.backend.school.SchoolStatus;

/** École dans la liste de l'admin ; {@code currentLicense} : licence en cours, {@code null} si aucune. */
public record SchoolSummaryDto(Long id, String name, String code, String city, String country, SchoolStatus status,
        LicenseDto currentLicense, Instant createdAt) {
}
