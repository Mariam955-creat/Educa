package com.educa.backend.school;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.educa.backend.common.web.PageResponse;
import com.educa.backend.school.dto.CreateLicenseRequest;
import com.educa.backend.school.dto.SchoolDetailDto;
import com.educa.backend.school.dto.SchoolManagerRequest;
import com.educa.backend.school.dto.SchoolRequest;
import com.educa.backend.school.dto.SchoolSummaryDto;
import com.educa.backend.school.dto.UpdateLicenseRequest;
import com.educa.backend.school.dto.UpdateSchoolRequest;

import jakarta.validation.Valid;

/** Écoles et licences (administration). */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSchoolController {

    private final SchoolService service;
    private final LicenseRegistryService registry;
    private final LicenseTransferService transfers;

    public AdminSchoolController(SchoolService service, LicenseRegistryService registry,
            LicenseTransferService transfers) {
        this.transfers = transfers;
        this.service = service;
        this.registry = registry;
    }

    /** Registre des licences, filtrable par situation (en cours, bientôt terminée, non renouvelée…) et par école. */
    @GetMapping("/licenses")
    public PageResponse<com.educa.backend.school.dto.AdminLicenseDto> licenses(
            @RequestParam(required = false) LicensePhase phase,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return registry.list(phase, q, Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    @GetMapping("/licenses/summary")
    public com.educa.backend.school.dto.LicenseRegistrySummary licenseSummary() {
        return registry.summary();
    }

    @GetMapping("/schools")
    public PageResponse<SchoolSummaryDto> search(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return PageResponse.of(service.search(q,
                PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.ASC, "name"))));
    }

    @PostMapping("/schools")
    @ResponseStatus(HttpStatus.CREATED)
    public SchoolDetailDto create(@Valid @RequestBody SchoolRequest request) {
        return service.create(request);
    }

    @GetMapping("/schools/{id}")
    public SchoolDetailDto detail(@PathVariable Long id) {
        return service.detail(id);
    }

    @PatchMapping("/schools/{id}")
    public SchoolDetailDto update(@PathVariable Long id, @Valid @RequestBody UpdateSchoolRequest request) {
        return service.update(id, request);
    }

    /** Désigne le gestionnaire de l'école (compte existant, qui reçoit le rôle SCHOOL_ADMIN). */
    @PutMapping("/schools/{id}/manager")
    public SchoolDetailDto setManager(@PathVariable Long id, @Valid @RequestBody SchoolManagerRequest request) {
        return service.setManager(id, request.email());
    }

    @PostMapping("/schools/{id}/licenses")
    @ResponseStatus(HttpStatus.CREATED)
    public SchoolDetailDto addLicense(@PathVariable Long id, @Valid @RequestBody CreateLicenseRequest request) {
        return service.addLicense(id, request);
    }

    @PatchMapping("/licenses/{id}")
    public SchoolDetailDto updateLicense(@PathVariable Long id, @Valid @RequestBody UpdateLicenseRequest request) {
        return service.updateLicense(id, request);
    }

    @GetMapping("/license-transfers")
    public java.util.List<com.educa.backend.school.dto.LicenseTransferDto> licenseTransfers(
            @RequestParam(required = false) LicenseTransferStatus status) {
        return transfers.list(status);
    }

    @PostMapping("/license-transfers/{id}/approve")
    public com.educa.backend.school.dto.LicenseTransferDto approveTransfer(@PathVariable Long id) {
        return transfers.approve(id);
    }

    @PostMapping("/license-transfers/{id}/reject")
    public com.educa.backend.school.dto.LicenseTransferDto rejectTransfer(@PathVariable Long id,
            @Valid @RequestBody com.educa.backend.school.dto.RejectTransferRequest request) {
        return transfers.reject(id, request.reason());
    }
}
