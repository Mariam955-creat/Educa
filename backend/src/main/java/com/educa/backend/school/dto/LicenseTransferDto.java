package com.educa.backend.school.dto;

import java.time.Instant;

import com.educa.backend.school.LicenseTransferStatus;

/** Demande de transfert de licence (gestionnaire et administration). */
public record LicenseTransferDto(Long id, Long fromSchoolId, String fromSchoolName, String fromSchoolCode,
        Long toSchoolId, String toSchoolName, String toSchoolCode, int seats, Instant licenseEndsAt, String reason,
        LicenseTransferStatus status, String adminReason, Instant createdAt, Instant decidedAt) {
}
