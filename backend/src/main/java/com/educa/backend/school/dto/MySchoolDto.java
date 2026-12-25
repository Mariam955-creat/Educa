package com.educa.backend.school.dto;

/**
 * École du gestionnaire connecté.
 *
 * @param trialAvailable l'école n'a encore eu aucune licence : l'essai gratuit est possible
 * @param usedSeats      élèves actifs (chacun occupe une place de la licence en cours)
 */
public record MySchoolDto(SchoolDetailDto school, boolean trialAvailable, long usedSeats) {
}
