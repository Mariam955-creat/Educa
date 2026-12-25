package com.educa.backend.certificate;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CertificateRepository extends JpaRepository<Certificate, Long> {

    Optional<Certificate> findByUserIdAndCourseId(Long userId, Long courseId);

    Optional<Certificate> findByVerificationCode(String verificationCode);

    /** Certificat au plus grand n° de série commençant par {@code prefix} (numéros à largeur fixe). */
    Optional<Certificate> findFirstBySerialNumberStartingWithOrderBySerialNumberDesc(String prefix);

    List<Certificate> findByUserIdOrderByIssuedAtDesc(Long userId);

    List<Certificate> findByUserIdIn(java.util.Collection<Long> userIds);

    Page<Certificate> findAllByOrderByIssuedAtDesc(Pageable pageable);
}
