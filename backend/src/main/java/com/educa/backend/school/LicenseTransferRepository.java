package com.educa.backend.school;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface LicenseTransferRepository extends JpaRepository<LicenseTransfer, Long> {

    Optional<LicenseTransfer> findFirstByFromSchoolIdOrderByCreatedAtDesc(Long schoolId);

    boolean existsByFromSchoolIdAndStatus(Long schoolId, LicenseTransferStatus status);

    List<LicenseTransfer> findByStatusOrderByCreatedAtAsc(LicenseTransferStatus status);

    List<LicenseTransfer> findAllByOrderByCreatedAtDesc();
}
