package com.educa.backend.school.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Transfert demandé par le gestionnaire : code de l'école qui reçoit la licence, motif facultatif. */
public record LicenseTransferRequest(@NotBlank @Size(max = 20) String targetCode, @Size(max = 500) String reason) {
}
