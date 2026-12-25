package com.educa.backend.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import com.educa.backend.config.EducaProperties;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Émission et vérification des JWT d'accès (HMAC-SHA256).
 */
@Service
public class JwtService {

    private final SecretKey key;
    private final long accessTtlSeconds;

    public JwtService(EducaProperties properties) {
        this.key = Keys.hmacShaKeyFor(properties.jwt().secret().getBytes(StandardCharsets.UTF_8));
        this.accessTtlSeconds = properties.jwt().accessTtlSeconds();
    }

    /** Claim des jetons émis avec un mot de passe provisoire. */
    public static final String PASSWORD_CHANGE_CLAIM = "pwc";

    public long getAccessTtlSeconds() {
        return accessTtlSeconds;
    }

    /**
     * @param mustChangePassword mot de passe provisoire : le jeton ne sert alors qu'à le changer (claim {@code pwc},
     *                           voir {@link JwtAuthenticationFilter})
     */
    public String generateAccessToken(Long userId, String email, List<String> roles, boolean mustChangePassword) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("email", email)
                .claim("roles", roles);
        if (mustChangePassword) {
            builder.claim(PASSWORD_CHANGE_CLAIM, true);
        }
        return builder
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(accessTtlSeconds)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * @return les claims si le token est valide, {@code null} sinon.
     */
    public Claims parse(String token) {
        try {
            Jws<Claims> jws = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token);
            return jws.getPayload();
        } catch (JwtException | IllegalArgumentException ex) {
            return null;
        }
    }
}
