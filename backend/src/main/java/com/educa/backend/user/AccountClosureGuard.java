package com.educa.backend.user;

/**
 * Consulté quand un utilisateur supprime lui-même son compte. Implémenté par les modules qui dépendent de {@code user}
 * (ex. {@code school} : un gestionnaire doit d'abord transmettre la gestion de son école).
 */
public interface AccountClosureGuard {

    /** Message expliquant pourquoi le compte ne peut pas encore être supprimé, {@code null} sinon. */
    String blockingReason(Long userId);
}
