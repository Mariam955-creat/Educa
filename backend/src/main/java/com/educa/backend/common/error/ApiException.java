package com.educa.backend.common.error;

import org.springframework.http.HttpStatus;

/**
 * Exception métier portant un statut HTTP. Interceptée par {@link GlobalExceptionHandler}.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    private final String code;
    private final java.util.Map<String, String> details;

    public ApiException(HttpStatus status, String message) {
        this(status, message, null, null);
    }

    /** Avec un code stable et des valeurs pour le message traduit côté frontend. */
    public ApiException(HttpStatus status, String message, String code, java.util.Map<String, String> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = details;
    }

    public String getCode() {
        return code;
    }

    public java.util.Map<String, String> getDetails() {
        return details;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
