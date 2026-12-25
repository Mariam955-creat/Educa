package com.educa.backend.enrollment;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProgressRepository extends JpaRepository<Progress, Long> {

    boolean existsByEnrollmentIdAndContentId(Long enrollmentId, Long contentId);

    long countByEnrollmentId(Long enrollmentId);

    /** Contenus terminés par inscription : lignes [enrollmentId, nombre]. */
    @org.springframework.data.jpa.repository.Query(
            "SELECT p.enrollmentId, count(p) FROM Progress p WHERE p.enrollmentId IN :ids GROUP BY p.enrollmentId")
    List<Object[]> countByEnrollmentIds(@org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids);

    List<Progress> findByEnrollmentId(Long enrollmentId);
}
