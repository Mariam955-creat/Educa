package com.educa.backend.course;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface GradeLevelRepository extends JpaRepository<GradeLevel, Long> {

    List<GradeLevel> findAllByOrderByPositionAscIdAsc();

    List<GradeLevel> findAllByActiveTrueOrderByPositionAscIdAsc();

    boolean existsByCodeIgnoreCase(String code);
}
