package com.educa.backend.school.dto;

import java.util.List;

/**
 * Résultat d'un import CSV : tout ou rien. Avec des erreurs, aucun élève n'est créé.
 *
 * @param created élèves créés, avec leur mot de passe provisoire
 * @param errors  erreurs par ligne du fichier (ligne 0 : le fichier entier)
 */
public record StudentImportResultDto(List<StudentCredentialDto> created, List<LineError> errors) {

    public record LineError(int line, String message) {
    }
}
