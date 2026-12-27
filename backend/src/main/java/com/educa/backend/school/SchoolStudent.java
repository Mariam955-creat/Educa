package com.educa.backend.school;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/** Élève d'une école : son compte (module user, par id), son matricule et son niveau scolaire (module course, par id). */
@Entity
@Table(name = "school_students")
@Getter
@Setter
@NoArgsConstructor
public class SchoolStudent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "school_id", nullable = false)
    private School school;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    /** Unique dans l'école ; l'identifiant de connexion est « CODE-MATRICULE ». */
    @Column(nullable = false, length = 20)
    private String matricule;

    @Column(name = "grade_level_id", nullable = false)
    private Long gradeLevelId;

    /** Archivé : compte désactivé, place libérée. */
    @Column(nullable = false)
    private boolean active = true;

    /** Bloqué par l'école : compte fermé, mais la place et la progression sont gardées. */
    @Column(nullable = false)
    private boolean suspended;

    /** Motif du blocage, visible seulement par l'école. */
    @Column(name = "suspension_reason", length = 300)
    private String suspensionReason;

    @Column(name = "suspended_at")
    private Instant suspendedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
