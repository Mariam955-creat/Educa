package com.educa.backend.payment;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "payments", uniqueConstraints = @UniqueConstraint(columnNames = { "provider", "provider_reference", "course_id" }))
@Getter
@Setter
@NoArgsConstructor
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** Id du cours acheté (module {@code course}). Pas de relation JPA : couplage par id. */
    /** Cours acheté ; {@code null} pour un pass d'abonnement. */
    @Column(name = "course_id")
    private Long courseId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentKind kind = PaymentKind.COURSE;

    /** Abonnement : fin de l'accès accordé par ce paiement (fixée à la confirmation). */
    @Column(name = "access_until")
    private Instant accessUntil;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentProvider provider;

    /** Référence chez le prestataire ; commune aux paiements d'un même panier. */
    @Column(name = "provider_reference", nullable = false)
    private String providerReference;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PaymentStatus status = PaymentStatus.PENDING;

    /** Licence école : école (module {@code school}, couplage par id), formule, places et durée achetées. */
    @Column(name = "school_id")
    private Long schoolId;

    @Column(name = "license_plan_code", length = 20)
    private String licensePlanCode;

    @Column(name = "license_seats")
    private Integer licenseSeats;

    @Column(name = "license_days")
    private Integer licenseDays;

    /** Nom facturé à la place de celui de l'acheteur (licence école : nom de l'école). */
    @Column(name = "billed_to")
    private String billedTo;

    @Column(name = "invoice_number", unique = true, length = 40)
    private String invoiceNumber;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
