package com.educa.backend.school.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/** Modification d'une formule par l'admin : seuls les champs renseignés changent. */
public record UpdateLicensePlanRequest(
        @Positive @Max(100000) Integer seats,
        @Positive @Max(3660) Integer durationDays,
        @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal price,
        Boolean active) {
}
