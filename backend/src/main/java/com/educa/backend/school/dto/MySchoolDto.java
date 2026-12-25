package com.educa.backend.school.dto;

/**
 * École du gestionnaire connecté.
 *
 * @param trialAvailable l'école n'a encore eu aucune licence : l'essai gratuit est possible
 */
public record MySchoolDto(SchoolDetailDto school, boolean trialAvailable) {
}
