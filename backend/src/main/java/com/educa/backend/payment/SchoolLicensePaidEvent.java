package com.educa.backend.payment;

import java.math.BigDecimal;

/**
 * Publié quand le paiement d'une licence école est confirmé, dans la transaction de la confirmation : le module
 * {@code school} crée alors la licence (le module {@code payment} ne dépend pas de {@code school}).
 */
public record SchoolLicensePaidEvent(Long paymentId, Long schoolId, String planCode, int seats, int days,
        BigDecimal amount) {
}
