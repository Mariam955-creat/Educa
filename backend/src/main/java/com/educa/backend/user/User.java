package com.educa.backend.user;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "preferred_language", nullable = false, length = 2)
    private String preferredLanguage = "fr";

    @Column(nullable = false)
    private boolean enabled = true;

    /** Titre professionnel (ex. « Développeur Java »), affiché aux apprenants pour un formateur. */
    @Column(length = 120)
    private String headline;

    @Column(columnDefinition = "text")
    private String bio;

    /** Code pays ISO 3166-1 alpha-2. */
    @Column(length = 2)
    private String country;

    @Column(length = 30)
    private String phone;

    /** Photo de profil : clé de stockage {@code avatars/<uuid>.<ext>}, {@code null} si aucune. */
    @Column(name = "photo_key", unique = true, length = 200)
    private String photoKey;

    @Column(name = "photo_type", length = 50)
    private String photoType;

    /** Profil visible des autres membres (celui d'un formateur l'est toujours). */
    @Column(name = "profile_public", nullable = false)
    private boolean profilePublic;

    /** Recevoir aussi les notifications par email. */
    @Column(name = "email_notifications", nullable = false)
    private boolean emailNotifications = true;

    /** Date de mise à la corbeille (compte supprimé par un admin, restaurable) ; {@code null} = compte actif. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** Identifiant de connexion d'un compte élève créé par une école ; {@code null} pour les autres comptes. */
    @Column(unique = true, length = 40)
    private String username;

    /** Mot de passe provisoire (créé ou réinitialisé par l'école) : à changer à la prochaine connexion. */
    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public void addRole(Role role) {
        this.roles.add(role);
    }
}
