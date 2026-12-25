package com.educa.backend.school.dto;

import java.time.Instant;

import com.educa.backend.school.LicenseStatus;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

/** Suspension / réactivation, prolongation ou changement du nombre de places (seuls les champs renseignés). */
public record UpdateLicenseRequest(LicenseStatus status, Instant endsAt, @Positive @Max(100000) Integer seats) {
}
