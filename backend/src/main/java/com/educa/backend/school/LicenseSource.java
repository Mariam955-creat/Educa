package com.educa.backend.school;

/** Origine d'une licence : saisie par l'administration (essai offert, virement, partenariat), paiement en ligne ou essai. */
public enum LicenseSource {
    MANUAL,
    PAYMENT,
    /** Essai gratuit choisi par le gestionnaire (une fois par école). */
    TRIAL,
    /** Reçue d'une autre école qui a arrêté (temps et places restants), validée par l'administration. */
    TRANSFER
}
