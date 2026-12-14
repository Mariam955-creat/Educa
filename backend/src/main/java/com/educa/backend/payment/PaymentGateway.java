package com.educa.backend.payment;

import java.math.BigDecimal;
import java.util.List;

/**
 * Prestataire de paiement. Seule {@link StripePaymentGateway} connaît l'API de Stripe ;
 * repli {@link DisabledPaymentGateway} si la clé du prestataire est absente
 * (même patron que {@code AiAssistant}/{@code DisabledAiAssistant}).
 */
public interface PaymentGateway {

    /**
     * Démarre un paiement unique (un ou plusieurs cours, ou un pass d'abonnement), renvoie l'URL de paiement hébergée
     * à laquelle rediriger l'utilisateur. {@code returnPath} est la page du frontend où revenir (suivie de
     * {@code ?payment=success|cancelled}). La devise est celle configurée pour ce prestataire (voir
     * {@code educa.payment.stripe.currency}).
     */
    CheckoutResult startCheckout(Long userId, String userEmail, List<CheckoutItem> items, String returnPath);

    /** Article à payer : {@code courseId} est {@code null} pour un abonnement, {@code name} est le libellé affiché. */
    record CheckoutItem(Long courseId, String name, BigDecimal amount) {
    }


    /** {@code amounts} : montant réellement facturé pour chaque article, dans l'ordre de la demande. */
    record CheckoutResult(String checkoutUrl, String providerReference, List<BigDecimal> amounts, String currency) {
    }
}
