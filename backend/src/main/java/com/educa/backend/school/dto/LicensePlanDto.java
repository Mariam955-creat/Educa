package com.educa.backend.school.dto;

import java.math.BigDecimal;

public record LicensePlanDto(Long id, String code, int seats, int durationDays, BigDecimal price, boolean trial,
        boolean active, int position) {
}
