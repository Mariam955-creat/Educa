package com.educa.backend.payment;

/** Objet d'un paiement : l'achat d'un cours précis, un pass d'abonnement, ou une licence école. */
public enum PaymentKind {
    COURSE,
    SUBSCRIPTION,
    /** Licence d'une école (module school), payée par son gestionnaire. */
    SCHOOL_LICENSE
}
