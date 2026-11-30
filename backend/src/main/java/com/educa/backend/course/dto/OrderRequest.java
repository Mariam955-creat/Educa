package com.educa.backend.course.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/** Identifiants de tous les éléments, dans l'ordre voulu. */
public record OrderRequest(@NotEmpty List<@NotNull Long> ids) {
}
