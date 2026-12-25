package com.educa.backend.enrollment;

import java.util.Optional;

/**
 * Accès d'un élève d'école à un cours grâce à la licence de son école. Implémentée par le module {@code school}
 * (qui dépend de {@code enrollment}, jamais l'inverse) — même patron que {@code CourseAudienceProvider}.
 */
public interface SchoolLicenseAccess {

    /** Décision pour un élève d'école ; vide si {@code userId} n'est pas un élève d'école. */
    Optional<Decision> decide(Long userId, Long courseId);

    enum Decision {
        /** Cours ouvert au niveau de l'élève, licence en cours : inscription gratuite, contenu accessible. */
        INCLUDED,
        /** Licence terminée ou suspendue, école suspendue ou élève archivé : contenu verrouillé. */
        LICENSE_INACTIVE,
        /** Cours hors de la licence (pas ouvert aux écoles ou pas à ce niveau). */
        NOT_INCLUDED
    }
}
