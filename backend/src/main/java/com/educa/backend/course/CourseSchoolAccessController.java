package com.educa.backend.course;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.educa.backend.common.web.PageResponse;
import com.educa.backend.course.dto.ConfirmSchoolAccessRequest;
import com.educa.backend.course.dto.CourseSchoolAccessDto;
import com.educa.backend.course.dto.UpdateSchoolAccessRequest;

import jakarta.validation.Valid;

/** Ouverture d'un cours aux licences école : proposition du formateur, confirmation par l'administration. */
@RestController
@RequestMapping("/api/v1")
public class CourseSchoolAccessController {

    private final CourseSchoolAccessService service;

    public CourseSchoolAccessController(CourseSchoolAccessService service) {
        this.service = service;
    }

    /** Propriétaire du cours ou admin (contrôle objet dans le service). */
    @GetMapping("/courses/{id}/school-access")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'ADMIN')")
    public CourseSchoolAccessDto get(@PathVariable Long id) {
        return service.get(id);
    }

    @PutMapping("/courses/{id}/school-access")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'ADMIN')")
    public CourseSchoolAccessDto update(@PathVariable Long id, @Valid @RequestBody UpdateSchoolAccessRequest request) {
        return service.update(id, request.schoolEligible(), request.gradeLevelIds());
    }

    /** Cours déjà validés dont l'ouverture aux écoles attend une confirmation. */
    @GetMapping("/admin/school-access-reviews")
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<CourseSchoolAccessDto> pending(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.of(service.pending(
                PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.ASC, "updatedAt"))));
    }

    @PostMapping("/admin/courses/{id}/school-access/confirm")
    @PreAuthorize("hasRole('ADMIN')")
    public CourseSchoolAccessDto confirm(@PathVariable Long id,
            @Valid @RequestBody(required = false) ConfirmSchoolAccessRequest request) {
        return service.confirm(id, request != null ? request.gradeLevelIds() : null);
    }
}
