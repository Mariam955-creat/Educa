package com.educa.backend.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.config.EducaProperties;
import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.StripeObject;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;

/** Europe : cartes, Apple Pay / Google Pay, SEPA — géré par Stripe Checkout (mode {@code payment}, achat unique). */
public class StripePaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(StripePaymentGateway.class);

    private final StripeClient client;
    private final EducaProperties.Payment.Stripe config;
    private final String publicBaseUrl;

    public StripePaymentGateway(StripeClient client, EducaProperties.Payment.Stripe config, String publicBaseUrl) {
        this.client = client;
        this.config = config;
        this.publicBaseUrl = publicBaseUrl;
    }

    @Override
    public CheckoutResult startCheckout(Long userId, String userEmail, List<CheckoutItem> items, String returnPath) {
        String currency = config.currency();
        List<BigDecimal> amounts = items.stream()
                .map(item -> item.amount().setScale(2, RoundingMode.HALF_UP))
                .toList();

        SessionCreateParams.Builder builder = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setCustomerEmail(userEmail)
                .setSuccessUrl(publicBaseUrl + returnPath + "?payment=success")
                .setCancelUrl(publicBaseUrl + returnPath + "?payment=cancelled")
                .putMetadata("userId", userId.toString())
                // une page de paiement oubliée ne reste pas payable : 31 min (Stripe impose au moins 30 min)
                .setExpiresAt(java.time.Instant.now().plusSeconds(31 * 60).getEpochSecond());
        for (int i = 0; i < items.size(); i++) {
            builder.addLineItem(SessionCreateParams.LineItem.builder()
                    .setQuantity(1L)
                    .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                            .setCurrency(currency)
                            .setUnitAmount(amounts.get(i).movePointRight(2).longValueExact())
                            .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                    .setName(items.get(i).name())
                                    .build())
                            .build())
                    .build());
        }
        String courseIds = items.stream().map(CheckoutItem::courseId).filter(Objects::nonNull)
                .map(String::valueOf).collect(Collectors.joining(","));
        if (!courseIds.isEmpty()) {
            builder.putMetadata("courseIds", courseIds);
        }
        SessionCreateParams params = builder.build();

        try {
            Session session = client.v1().checkout().sessions().create(params);
            return new CheckoutResult(session.getUrl(), session.getId(), amounts, currency.toUpperCase());
        } catch (StripeException e) {
            log.error("Création de session Stripe Checkout échouée", e);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Paiement Stripe indisponible pour le moment");
        }
    }

    @Override
    public boolean cancelCheckout(String providerReference) {
        try {
            Session session = client.v1().checkout().sessions().retrieve(providerReference);
            if ("complete".equals(session.getStatus())) {
                return false;
            }
            if ("open".equals(session.getStatus())) {
                client.v1().checkout().sessions().expire(providerReference);
            }
            return true;
        } catch (StripeException e) {
            log.error("Annulation de la session Stripe {} échouée", providerReference, e);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Paiement Stripe indisponible pour le moment");
        }
    }

    /** Vérifie la signature puis extrait les données utiles de l'évènement — seul ce module connaît les types Stripe. */
    public StripeEventResult parseWebhook(String payload, String sigHeader) {
        Event event;
        try {
            event = com.stripe.net.Webhook.constructEvent(payload, sigHeader, config.webhookSecret());
        } catch (SignatureVerificationException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Signature Stripe invalide");
        }

        StripeObject object = event.getDataObjectDeserializer().getObject().orElse(null);
        if ("checkout.session.completed".equals(event.getType()) && object instanceof Session session) {
            return new StripeEventResult(event.getType(), session.getId());
        }
        return new StripeEventResult(event.getType(), null);
    }

    /** Résultat d'un évènement webhook Stripe, indépendant du SDK — c'est tout ce que {@code PaymentService} reçoit. */
    public record StripeEventResult(String type, String checkoutSessionId) {
    }
}
