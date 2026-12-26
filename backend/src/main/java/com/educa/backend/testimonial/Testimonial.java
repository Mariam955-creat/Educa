package com.educa.backend.testimonial;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Témoignage d'un compte sur la plateforme (un seul par compte). Couplage par id avec {@code user}. */
@Entity
@Table(name = "testimonials")
@Getter
@Setter
@NoArgsConstructor
public class Testimonial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private TestimonialAudience audience;

    @Column(nullable = false, length = 600)
    private String body;

    @Column(nullable = false)
    private short stars;

    @Column(nullable = false, length = 2)
    private String language;

    /** Date du consentement à la publication (nom et photo). */
    @Column(name = "consent_at", nullable = false)
    private Instant consentAt;

    @Column(name = "video_key")
    private String videoKey;

    @Column(name = "video_type", length = 50)
    private String videoType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TestimonialStatus status = TestimonialStatus.PENDING;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    private boolean featured;

    /** Ordre d'affichage des témoignages mis en avant (croissant). */
    private int position;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "reviewed_by")
    private Long reviewedBy;
}
