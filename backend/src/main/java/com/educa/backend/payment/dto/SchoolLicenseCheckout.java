package com.educa.backend.payment.dto;

import java.math.BigDecimal;

/**
 * Achat d'une licence école, préparé par le module {@code school} : la formule, les places, la durée et le prix
 * sont recopiés dans le paiement. {@code schoolName} figure sur la facture.
 */
public record SchoolLicenseCheckout(Long schoolId, String schoolName, String planCode, int seats, int days,
        BigDecimal price) {
}
