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

    /**
     * Annule une session de paiement encore ouverte, pour qu'elle ne puisse plus être payée. Renvoie {@code false}
     * si la session a déjà été payée (la confirmation est en route), {@code true} sinon (annulée ou déjà expirée).
     */
    default boolean cancelCheckout(String providerReference) {
        return true;
    }

    /** Article à payer : {@code courseId} est {@code null} pour un abonnement, {@code name} est le libellé affiché. */
    record CheckoutItem(Long courseId, String name, BigDecimal amount) {
    }


    /** {@code amounts} : montant réellement facturé pour chaque article, dans l'ordre de la demande. */
    record CheckoutResult(String checkoutUrl, String providerReference, List<BigDecimal> amounts, String currency) {
    }
}
