package com.educa.backend.school.dto;

import jakarta.validation.constraints.NotBlank;

/** Formule choisie pour un paiement en ligne. */
public record LicenseCheckoutRequest(@NotBlank String planCode) {
}
