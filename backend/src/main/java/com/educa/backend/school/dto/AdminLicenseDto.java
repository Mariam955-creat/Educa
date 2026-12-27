package com.educa.backend.school.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.educa.backend.school.LicensePhase;
import com.educa.backend.school.LicenseSource;

/**
 * Ligne du registre des licences (administration).
 *
 * @param usedSeats élèves actifs de l'école (utile pour une licence en cours)
 * @param daysLeft  jours restants avant la fin (négatif si terminée)
 */
public record AdminLicenseDto(Long id, Long schoolId, String schoolName, String schoolCode, String planCode, int seats,
        long usedSeats, Instant startsAt, Instant endsAt, long daysLeft, BigDecimal price, LicenseSource source,
        LicensePhase phase) {
}
