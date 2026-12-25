package com.educa.backend.school;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LicensePlanRepository extends JpaRepository<LicensePlan, Long> {

    List<LicensePlan> findAllByOrderByPositionAsc();

    List<LicensePlan> findAllByActiveTrueOrderByPositionAsc();

    Optional<LicensePlan> findByCodeIgnoreCase(String code);
}
