package com.educa.backend.school;

/** Situation d'une licence dans le registre de l'administration (calculée, non stockée). */
public enum LicensePhase {
    /** Donne accès aux cours, plus de 30 jours restants. */
    CURRENT,
    /** Donne accès aux cours, se termine dans 30 jours ou moins. */
    EXPIRING,
    /** Commence plus tard (renouvellement anticipé, licence programmée). */
    UPCOMING,
    /** Terminée, et l'école a une licence plus récente. */
    RENEWED,
    /** Terminée sans licence suivante : l'école n'a plus accès (abandon ou renouvellement en attente). */
    LAPSED,
    /** Suspendue par l'administration. */
    SUSPENDED
}
