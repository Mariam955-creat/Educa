package com.educa.backend.user;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByPhotoKeyAndDeletedAtIsNull(String photoKey);

    long countByRoles_NameAndDeletedAtIsNull(RoleName name);

    /** Comptes actifs d'un rôle (ex. les administrateurs à notifier). */
    List<User> findByRoles_NameAndEnabledTrueAndDeletedAtIsNull(RoleName name);

    long countByEnabledFalseAndDeletedAtIsNull();

    long countByCreatedAtAfterAndDeletedAtIsNull(java.time.Instant since);

    long countByDeletedAtIsNull();

    List<User> findByDeletedAtIsNotNullOrderByDeletedAtDesc();

    boolean existsByEmailIgnoreCase(String email);

    Optional<User> findByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCase(String username);

    /** Connexion : par email, ou par identifiant pour un compte élève. */
    default Optional<User> findByLogin(String login) {
        String value = login.trim();
        return value.contains("@") ? findByEmailIgnoreCase(value) : findByUsernameIgnoreCase(value);
    }

    @Query("""
            select u from User u
            where u.deletedAt is null
              and (cast(:q as string) is null
               or lower(u.fullName) like lower(concat('%', cast(:q as string), '%'))
               or lower(u.email) like lower(concat('%', cast(:q as string), '%')))
            order by u.createdAt desc
            """)
    Page<User> search(@Param("q") String q, Pageable pageable);
}
