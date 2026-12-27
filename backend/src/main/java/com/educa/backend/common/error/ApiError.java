package com.educa.backend.common.error;

import java.time.Instant;
import java.util.List;

/**
 * Format d'erreur homogène renvoyé par l'API (voir docs/02-conception.md §4).
 */
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        List<FieldViolation> fieldErrors,
        /** Code stable pour le frontend (ex. {@code SCHOOL_ACCOUNT_SUSPENDED}), {@code null} le plus souvent. */
        String code,
        /** Valeurs utiles au message affiché (ex. nom de l'école), {@code null} le plus souvent. */
        java.util.Map<String, String> details) {

    public record FieldViolation(String field, String message) {
    }

    public static ApiError of(int status, String error, String message, String path) {
        return new ApiError(Instant.now(), status, error, message, path, List.of(), null, null);
    }

    public static ApiError of(int status, String error, String message, String path, List<FieldViolation> fieldErrors) {
        return new ApiError(Instant.now(), status, error, message, path, fieldErrors, null, null);
    }

    public ApiError withCode(String code, java.util.Map<String, String> details) {
        return new ApiError(timestamp, status, error, message, path, fieldErrors, code, details);
    }
}
