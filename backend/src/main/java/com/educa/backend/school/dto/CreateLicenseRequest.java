package com.educa.backend.school.dto;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Licence saisie par l'admin. Avec {@code planCode}, les valeurs de la formule servent de défaut (chaque champ
 * renseigné les remplace) ; sans formule (sur mesure), {@code seats} et {@code durationDays} sont obligatoires.
 * {@code startsAt} absent : à la fin de la licence en cours, sinon maintenant.
 */
public record CreateLicenseRequest(
        @Size(max = 20) String planCode,
        @Positive @Max(100000) Integer seats,
        @Positive @Max(3660) Integer durationDays,
        Instant startsAt,
        @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal price,
        @Size(max = 500) String note) {
}
