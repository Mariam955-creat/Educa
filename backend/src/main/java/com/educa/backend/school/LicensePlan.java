package com.educa.backend.school;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Formule proposée aux écoles (Essai, Classe, Établissement, Campus) ; libellé traduit par son code côté interface. */
@Entity
@Table(name = "license_plans")
@Getter
@Setter
@NoArgsConstructor
public class LicensePlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false)
    private int seats;

    @Column(name = "duration_days", nullable = false)
    private int durationDays;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    /** Essai gratuit (une seule fois par école, voir l'étape « paiement »). */
    @Column(nullable = false)
    private boolean trial;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private int position;
}
