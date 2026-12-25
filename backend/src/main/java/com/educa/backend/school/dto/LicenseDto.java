package com.educa.backend.school.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.educa.backend.school.LicenseSource;
import com.educa.backend.school.LicenseStatus;

/**
 * @param planCode code de la formule reprise ({@code null} : licence sur mesure)
 * @param current  donne accès aux cours maintenant (active et dans sa période)
 */
public record LicenseDto(Long id, String planCode, int seats, Instant startsAt, Instant endsAt, BigDecimal price,
        LicenseStatus status, LicenseSource source, String note, boolean current, Instant createdAt) {
}
