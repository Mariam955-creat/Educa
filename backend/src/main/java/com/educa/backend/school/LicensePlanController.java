package com.educa.backend.school;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.educa.backend.school.dto.LicensePlanDto;
import com.educa.backend.school.dto.UpdateLicensePlanRequest;

import jakarta.validation.Valid;

/** Formules des licences école : liste publique (page de présentation) et modification par l'administration. */
@RestController
@RequestMapping("/api/v1")
public class LicensePlanController {

    private final LicensePlanService service;

    public LicensePlanController(LicensePlanService service) {
        this.service = service;
    }

    @GetMapping("/license-plans")
    public List<LicensePlanDto> active() {
        return service.listActive();
    }

    @GetMapping("/admin/license-plans")
    @PreAuthorize("hasRole('ADMIN')")
    public List<LicensePlanDto> all() {
        return service.listAll();
    }

    @PatchMapping("/admin/license-plans/{code}")
    @PreAuthorize("hasRole('ADMIN')")
    public LicensePlanDto update(@PathVariable String code, @Valid @RequestBody UpdateLicensePlanRequest request) {
        return service.update(code, request);
    }
}
