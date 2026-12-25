package com.educa.backend.school;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SchoolLicenseRepository extends JpaRepository<SchoolLicense, Long> {

    List<SchoolLicense> findBySchoolIdOrderByStartsAtDesc(Long schoolId);

    List<SchoolLicense> findBySchoolIdIn(Collection<Long> schoolIds);

    boolean existsByPaymentId(Long paymentId);

    List<SchoolLicense> findByPriceGreaterThan(java.math.BigDecimal price);

    boolean existsBySchoolId(Long schoolId);
}
