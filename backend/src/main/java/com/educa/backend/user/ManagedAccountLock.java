package com.educa.backend.user;

import java.util.Optional;

/**
 * Raison pour laquelle un compte géré (élève) est fermé, fournie par le module qui gère ces comptes ({@code school}),
 * pour expliquer le refus de connexion. Déclarée ici pour éviter une dépendance de {@code user} vers {@code school}.
 */
public interface ManagedAccountLock {

    Optional<Lock> lockOf(Long userId);

    /** {@code suspended} : bloqué par l'école ; sinon archivé (a quitté l'école). */
    record Lock(boolean suspended, String schoolName) {
    }
}
