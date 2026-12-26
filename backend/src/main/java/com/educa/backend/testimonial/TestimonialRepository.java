package com.educa.backend.testimonial;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TestimonialRepository extends JpaRepository<Testimonial, Long> {

    Optional<Testimonial> findByUserId(Long userId);

    List<Testimonial> findByStatus(TestimonialStatus status);

    long countByStatus(TestimonialStatus status);

    @Query("""
            select t from Testimonial t
            where (:status is null or t.status = :status) and (:audience is null or t.audience = :audience)
            order by t.updatedAt desc
            """)
    Page<Testimonial> search(@Param("status") TestimonialStatus status,
            @Param("audience") TestimonialAudience audience, Pageable pageable);
}
