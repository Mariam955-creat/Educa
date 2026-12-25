package com.educa.backend.school;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SchoolStudentRepository extends JpaRepository<SchoolStudent, Long> {

    List<SchoolStudent> findBySchoolIdOrderByCreatedAtDesc(Long schoolId);

    Optional<SchoolStudent> findByIdAndSchoolId(Long id, Long schoolId);

    long countBySchoolIdAndActiveTrue(Long schoolId);

    Optional<SchoolStudent> findByUserId(Long userId);

    long countBySchoolId(Long schoolId);

    boolean existsBySchoolIdAndMatriculeIgnoreCase(Long schoolId, String matricule);
}
