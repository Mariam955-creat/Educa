package com.educa.backend.school;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SchoolRepository extends JpaRepository<School, Long> {

    boolean existsByCodeIgnoreCase(String code);

    java.util.Optional<School> findByCodeIgnoreCase(String code);

    java.util.Optional<School> findByManagerUserId(Long managerUserId);

    /** Recherche par nom, code ou ville (insensible à la casse) ; {@code q} vide : toutes les écoles. */
    @Query("""
            SELECT s FROM School s
            WHERE :q = '' OR lower(s.name) LIKE concat('%', :q, '%') OR lower(s.code) LIKE concat('%', :q, '%')
               OR lower(coalesce(s.city, '')) LIKE concat('%', :q, '%')
            """)
    Page<School> search(@Param("q") String q, Pageable pageable);
}
