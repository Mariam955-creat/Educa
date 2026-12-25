package com.educa.backend.course.dto;

/** Niveau scolaire ; {@code name} sert de libellé quand l'interface n'a pas de traduction pour {@code code}. */
public record GradeLevelDto(Long id, String code, String name, int position, boolean active) {
}
