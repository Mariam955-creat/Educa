package com.educa.backend.school.dto;

import java.time.Instant;
import java.util.List;

import com.educa.backend.school.SchoolStatus;

/** Fiche d'une école, avec toutes ses licences (les plus récentes d'abord). */
public record SchoolDetailDto(Long id, String name, String code, String city, String country, String contactEmail,
        String phone, SchoolStatus status, LicenseDto currentLicense, List<LicenseDto> licenses, Instant createdAt) {
}
