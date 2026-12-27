package com.educa.backend.security;

import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Jetons d'accès révoqués avant leur expiration (compte bloqué, désactivé ou supprimé) : le jeton est sans état,
 * donc on retient en mémoire, le temps de sa durée de vie, la date de révocation de chaque compte concerné.
 * Tout jeton émis avant cette date est refusé ; la session se termine dès la requête suivante.
 */
@Component
public class AccessRevocations {

    private final Map<Long, Instant> revokedAt = new ConcurrentHashMap<>();
    private final long ttlSeconds;

    public AccessRevocations(JwtService jwtService) {
        this.ttlSeconds = jwtService.getAccessTtlSeconds();
    }

    public void revoke(Long userId) {
        Instant now = Instant.now();
        revokedAt.put(userId, now);
        revokedAt.values().removeIf(at -> at.isBefore(now.minusSeconds(ttlSeconds + 60)));
    }

    /** Compte rouvert : ses nouvelles sessions sont acceptées (les anciennes ont déjà été fermées côté client). */
    public void clear(Long userId) {
        revokedAt.remove(userId);
    }

    /** Le jeton a été émis avant la révocation du compte (précision de la seconde, comme le claim {@code iat}). */
    public boolean isRevoked(Long userId, Date issuedAt) {
        Instant at = revokedAt.get(userId);
        return at != null && issuedAt != null && !issuedAt.toInstant().isAfter(at);
    }
}
