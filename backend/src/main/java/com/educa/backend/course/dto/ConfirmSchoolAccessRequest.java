package com.educa.backend.course.dto;

import java.util.List;

import jakarta.validation.constraints.Size;

/** Confirmation par l'admin ; {@code gradeLevelIds} facultatif : s'il est fourni, il remplace les niveaux proposés. */
public record ConfirmSchoolAccessRequest(@Size(max = 50) List<Long> gradeLevelIds) {
}
