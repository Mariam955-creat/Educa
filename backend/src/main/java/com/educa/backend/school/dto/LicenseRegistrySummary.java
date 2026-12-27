package com.educa.backend.school.dto;

import java.math.BigDecimal;

/**
 * Indicateurs du registre des licences.
 *
 * @param schoolsWithLicense écoles qui ont accès aux cours aujourd'hui
 * @param expiringSoon       licences en cours qui se terminent dans 30 jours ou moins
 * @param lapsedSchools      écoles dont la dernière licence est terminée, sans licence suivante
 * @param upcoming           licences programmées (pas encore commencées)
 * @param revenue12Months    licences payées en ligne ces 12 derniers mois
 */
public record LicenseRegistrySummary(long schoolsWithLicense, long expiringSoon, long lapsedSchools, long upcoming,
        long seatsSold, long seatsUsed, BigDecimal revenue12Months) {
}
