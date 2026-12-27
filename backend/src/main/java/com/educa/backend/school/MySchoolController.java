package com.educa.backend.school;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.educa.backend.payment.dto.CheckoutResponse;
import com.educa.backend.school.dto.LicenseCheckoutRequest;
import com.educa.backend.school.dto.MySchoolDto;
import com.educa.backend.school.dto.SchoolRequest;
import com.educa.backend.school.dto.UpdateSchoolRequest;
import com.educa.backend.security.CurrentUser;

import jakarta.validation.Valid;

/** Espace du gestionnaire d'école : inscription de l'école, coordonnées, essai gratuit, paiement d'une formule. */
@RestController
@RequestMapping("/api/v1/me/school")
public class MySchoolController {

    private final SchoolService service;
    private final SchoolStudentService studentService;
    private final LicenseTransferService transferService;

    public MySchoolController(SchoolService service, SchoolStudentService studentService,
            LicenseTransferService transferService) {
        this.transferService = transferService;
        this.service = service;
        this.studentService = studentService;
    }

    /** Tableau de bord : élèves, inscriptions, progression et certificats, par niveau et par cours. */
    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('SCHOOL_ADMIN')")
    public com.educa.backend.school.dto.SchoolDashboardDto dashboard() {
        return studentService.dashboard(CurrentUser.id());
    }

    /** Inscrit une école ; l'utilisateur connecté en devient le gestionnaire. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("isAuthenticated()")
    public MySchoolDto register(@Valid @RequestBody SchoolRequest request) {
        return service.register(CurrentUser.id(), request);
    }

    @GetMapping
    @PreAuthorize("hasRole('SCHOOL_ADMIN')")
    public MySchoolDto mine() {
        return service.mine(CurrentUser.id());
    }

    @PatchMapping
    @PreAuthorize("hasRole('SCHOOL_ADMIN')")
    public MySchoolDto update(@Valid @RequestBody UpdateSchoolRequest request) {
        return service.updateMine(CurrentUser.id(), request);
    }

    @PostMapping("/trial")
    @PreAuthorize("hasRole('SCHOOL_ADMIN')")
    public MySchoolDto startTrial() {
        return service.startTrial(CurrentUser.id());
    }

    @PostMapping("/checkout")
    @PreAuthorize("hasRole('SCHOOL_ADMIN')")
    public CheckoutResponse checkout(@Valid @RequestBody LicenseCheckoutRequest request) {
        return service.checkout(CurrentUser.id(), request.planCode());
    }

    /** Passation : la gestion de l'école passe à un autre compte (confirmé par le mot de passe). */
    @PostMapping("/handover")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void handOver(@Valid @RequestBody com.educa.backend.school.dto.HandoverRequest request) {
        service.handOver(CurrentUser.id(), request.email(), request.password());
    }

    /** Dernière demande de transfert de licence de l'école ({@code 204} s'il n'y en a pas). */
    @GetMapping("/license-transfer")
    public org.springframework.http.ResponseEntity<com.educa.backend.school.dto.LicenseTransferDto> licenseTransfer() {
        return transferService.latest(CurrentUser.id()).map(org.springframework.http.ResponseEntity::ok)
                .orElse(org.springframework.http.ResponseEntity.noContent().build());
    }

    @PostMapping("/license-transfer")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public com.educa.backend.school.dto.LicenseTransferDto requestTransfer(
            @Valid @RequestBody com.educa.backend.school.dto.LicenseTransferRequest request) {
        return transferService.request(CurrentUser.id(), request.targetCode(), request.reason());
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/license-transfer")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void cancelTransfer() {
        transferService.cancel(CurrentUser.id());
    }
}
