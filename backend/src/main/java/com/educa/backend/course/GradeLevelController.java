package com.educa.backend.course;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.educa.backend.course.dto.GradeLevelDto;
import com.educa.backend.course.dto.GradeLevelRequest;
import com.educa.backend.course.dto.UpdateGradeLevelRequest;

import jakarta.validation.Valid;

/** Niveaux scolaires : liste publique (niveaux actifs) et gestion par l'administration. */
@RestController
@RequestMapping("/api/v1")
public class GradeLevelController {

    private final GradeLevelService service;

    public GradeLevelController(GradeLevelService service) {
        this.service = service;
    }

    @GetMapping("/grade-levels")
    public List<GradeLevelDto> active() {
        return service.listActive();
    }

    @GetMapping("/admin/grade-levels")
    @PreAuthorize("hasRole('ADMIN')")
    public List<GradeLevelDto> all() {
        return service.listAll();
    }

    @PostMapping("/admin/grade-levels")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public GradeLevelDto create(@Valid @RequestBody GradeLevelRequest request) {
        return service.create(request);
    }

    @PatchMapping("/admin/grade-levels/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public GradeLevelDto update(@PathVariable Long id, @Valid @RequestBody UpdateGradeLevelRequest request) {
        return service.update(id, request);
    }
}
