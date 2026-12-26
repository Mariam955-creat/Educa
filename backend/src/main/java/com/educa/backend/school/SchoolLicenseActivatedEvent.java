package com.educa.backend.school;

/** Publié à la création d'une licence (essai, paiement ou saisie par l'admin) d'une école qui a un gestionnaire. */
public record SchoolLicenseActivatedEvent(Long schoolId, Long managerUserId) {
}
