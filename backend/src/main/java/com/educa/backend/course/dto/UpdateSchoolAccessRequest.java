package com.educa.backend.course.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Ouverture aux écoles proposée par le formateur (ou fixée par l'admin) : au moins un niveau si éligible. */
public record UpdateSchoolAccessRequest(@NotNull Boolean schoolEligible, @NotNull @Size(max = 50) List<Long> gradeLevelIds) {
}
