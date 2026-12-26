package com.educa.backend.testimonial;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Invitation à témoigner déjà envoyée à ce compte (une seule fois). */
@Entity
@Table(name = "testimonial_invitations")
@Getter
@Setter
@NoArgsConstructor
public class TestimonialInvitation {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private TestimonialAudience audience;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt = Instant.now();
}
