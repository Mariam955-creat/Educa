package com.educa.backend.school;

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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "schools")
@Getter
@Setter
@NoArgsConstructor
public class School {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    /** Code court unique, en majuscules (ex. {@code LDK}) : préfixe des identifiants des élèves. */
    @Column(nullable = false, unique = true, length = 10)
    private String code;

    @Column(length = 100)
    private String city;

    @Column(length = 100)
    private String country;

    @Column(name = "contact_email")
    private String contactEmail;

    @Column(length = 40)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private SchoolStatus status = SchoolStatus.ACTIVE;

    /** Gestionnaire (compte {@code SCHOOL_ADMIN}, module user — couplage par id) ; une école au plus par compte. */
    @Column(name = "manager_user_id", unique = true)
    private Long managerUserId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
