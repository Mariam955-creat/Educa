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

    public MySchoolController(SchoolService service, SchoolStudentService studentService) {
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
}
