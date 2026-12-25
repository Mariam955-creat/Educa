package com.educa.backend.school;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Licence d'une école : nombre de places sur une période. */
@Entity
@Table(name = "school_licenses")
@Getter
@Setter
@NoArgsConstructor
public class SchoolLicense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "school_id", nullable = false)
    private School school;

    /** Formule reprise (ses valeurs sont recopiées : une licence ne change pas si la formule est modifiée). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plan_id")
    private LicensePlan plan;

    @Column(nullable = false)
    private int seats;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LicenseStatus status = LicenseStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LicenseSource source = LicenseSource.MANUAL;

    @Column(length = 500)
    private String note;

    /** Paiement à l'origine de la licence (module payment) : une licence au plus par paiement. */
    @Column(name = "payment_id", unique = true)
    private Long paymentId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Donne accès aux cours à l'instant {@code now} (statut actif et période en cours). */
    public boolean isCurrent(Instant now) {
        return status == LicenseStatus.ACTIVE && !now.isBefore(startsAt) && now.isBefore(endsAt);
    }
}
