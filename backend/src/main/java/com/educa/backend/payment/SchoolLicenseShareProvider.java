package com.educa.backend.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Part des formateurs sur les licences école, calculée par le module {@code school} (qui dépend de
 * {@code payment}, jamais l'inverse) — même patron que {@link SubscriptionUsageProvider}.
 */
public interface SchoolLicenseShareProvider {

    /** Parts revenant aux cours demandés, une ligne par licence et par cours. */
    List<LicenseShare> sharesFor(Set<Long> courseIds);

    /**
     * @param licenseId   licence d'où vient la part
     * @param schoolName  école titulaire (affichée à la place d'un acheteur)
     * @param enrollments inscriptions faites au cours grâce à cette licence
     * @param amount      part du cours (arrondie au centime inférieur)
     * @param date        début de la licence
     */
    record LicenseShare(Long licenseId, Long courseId, String schoolName, int enrollments, BigDecimal amount,
            String currency, Instant date) {
    }
}
