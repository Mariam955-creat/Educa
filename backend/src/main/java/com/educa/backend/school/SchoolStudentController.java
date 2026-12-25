package com.educa.backend.school;

import java.io.IOException;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.web.PageResponse;
import com.educa.backend.school.dto.CreateStudentRequest;
import com.educa.backend.school.dto.CredentialsPdfRequest;
import com.educa.backend.school.dto.StudentCredentialDto;
import com.educa.backend.school.dto.StudentDto;
import com.educa.backend.school.dto.StudentImportResultDto;
import com.educa.backend.school.dto.UpdateStudentRequest;
import com.educa.backend.security.CurrentUser;

import jakarta.validation.Valid;

/** Élèves de l'école du gestionnaire connecté. */
@RestController
@RequestMapping("/api/v1/me/school/students")
@PreAuthorize("hasRole('SCHOOL_ADMIN')")
public class SchoolStudentController {

    /** Taille maximale du fichier d'import (2 000 lignes tiennent largement). */
    private static final long MAX_IMPORT_BYTES = 1024 * 1024;

    private final SchoolStudentService service;

    public SchoolStudentController(SchoolStudentService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<StudentDto> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long gradeLevelId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        int safeSize = Math.min(Math.max(size, 1), 200);
        return PageResponse.of(service.list(CurrentUser.id(), q, gradeLevelId, active,
                PageRequest.of(Math.max(page, 0), safeSize)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StudentCredentialDto create(@Valid @RequestBody CreateStudentRequest request) {
        return service.create(CurrentUser.id(), request);
    }

    /** Import CSV (tout ou rien) ; les erreurs éventuelles sont dans la réponse, avec leur ligne. */
    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public StudentImportResultDto importCsv(@RequestPart MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Fichier vide");
        }
        if (file.getSize() > MAX_IMPORT_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Fichier trop volumineux (1 Mo au plus)");
        }
        return service.importCsv(CurrentUser.id(), file.getBytes());
    }

    @PatchMapping("/{id}")
    public StudentDto update(@PathVariable Long id, @Valid @RequestBody UpdateStudentRequest request) {
        return service.update(CurrentUser.id(), id, request);
    }

    @GetMapping("/{id}/courses")
    public java.util.List<com.educa.backend.school.dto.StudentCourseDto> courses(@PathVariable Long id) {
        return service.courses(CurrentUser.id(), id);
    }

    @PostMapping("/{id}/reset-password")
    public StudentCredentialDto resetPassword(@PathVariable Long id) {
        return service.resetPassword(CurrentUser.id(), id);
    }

    /** Fiches PDF des identifiants, à imprimer et distribuer aux élèves. */
    @PostMapping("/credentials-pdf")
    public ResponseEntity<Resource> credentialsPdf(@Valid @RequestBody CredentialsPdfRequest request,
            @RequestParam(required = false) String lang) {
        byte[] pdf = service.credentialsPdf(CurrentUser.id(), request, lang);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"identifiants-eleves.pdf\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new ByteArrayResource(pdf));
    }
}
