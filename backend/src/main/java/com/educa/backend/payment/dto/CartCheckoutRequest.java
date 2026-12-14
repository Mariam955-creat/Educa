package com.educa.backend.payment.dto;

import java.util.List;

import com.educa.backend.payment.PaymentProvider;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Cours du panier à régler en une fois. Les prix ne sont jamais envoyés : le serveur applique les siens. */
public record CartCheckoutRequest(
        @NotEmpty @Size(max = 20) List<@NotNull Long> courseIds,
        @NotNull PaymentProvider provider) {
}
