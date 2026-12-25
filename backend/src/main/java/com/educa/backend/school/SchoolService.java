package com.educa.backend.school;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ConflictException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.school.dto.CreateLicenseRequest;
import com.educa.backend.school.dto.LicenseDto;
import com.educa.backend.school.dto.SchoolDetailDto;
import com.educa.backend.school.dto.SchoolRequest;
import com.educa.backend.school.dto.SchoolSummaryDto;
import com.educa.backend.school.dto.UpdateLicenseRequest;
import com.educa.backend.school.dto.UpdateSchoolRequest;

/** Écoles et licences, gérées par l'administration. */
@Service
public class SchoolService {

    private final SchoolRepository schoolRepository;
    private final SchoolLicenseRepository licenseRepository;
    private final LicensePlanService planService;

    public SchoolService(SchoolRepository schoolRepository, SchoolLicenseRepository licenseRepository,
            LicensePlanService planService) {
        this.schoolRepository = schoolRepository;
        this.licenseRepository = licenseRepository;
        this.planService = planService;
    }

    // ---------- écoles ----------

    @Transactional(readOnly = true)
    public Page<SchoolSummaryDto> search(String q, Pageable pageable) {
        String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        Page<School> page = schoolRepository.search(query, pageable);
        Instant now = Instant.now();
        Map<Long, List<SchoolLicense>> licenses = licenseRepository
                .findBySchoolIdIn(page.getContent().stream().map(School::getId).toList()).stream()
                .collect(Collectors.groupingBy(license -> license.getSchool().getId()));
        return page.map(school -> new SchoolSummaryDto(school.getId(), school.getName(), school.getCode(),
                school.getCity(), school.getCountry(), school.getStatus(),
                currentOf(licenses.getOrDefault(school.getId(), List.of()), now), school.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public SchoolDetailDto detail(Long id) {
        return toDetail(require(id));
    }

    @Transactional
    public SchoolDetailDto create(SchoolRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (schoolRepository.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Ce code d'école est déjà utilisé");
        }
        School school = new School();
        school.setCode(code);
        school.setName(request.name().trim());
        school.setCity(blankToNull(request.city()));
        school.setCountry(blankToNull(request.country()));
        school.setContactEmail(blankToNull(request.contactEmail()));
        school.setPhone(blankToNull(request.phone()));
        return toDetail(schoolRepository.save(school));
    }

    @Transactional
    public SchoolDetailDto update(Long id, UpdateSchoolRequest request) {
        School school = require(id);
        if (request.name() != null) {
            if (request.name().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Le nom de l'école est obligatoire");
            }
            school.setName(request.name().trim());
        }
        if (request.city() != null) {
            school.setCity(blankToNull(request.city()));
        }
        if (request.country() != null) {
            school.setCountry(blankToNull(request.country()));
        }
        if (request.contactEmail() != null) {
            school.setContactEmail(blankToNull(request.contactEmail()));
        }
        if (request.phone() != null) {
            school.setPhone(blankToNull(request.phone()));
        }
        if (request.status() != null) {
            school.setStatus(request.status());
        }
        return toDetail(school);
    }

    // ---------- licences ----------

    /**
     * Licence saisie par l'admin. Sans date de début, elle prend la suite de la licence active qui finit le plus
     * tard (renouvellement sans interruption), sinon elle commence maintenant.
     */
    @Transactional
    public SchoolDetailDto addLicense(Long schoolId, CreateLicenseRequest request) {
        School school = require(schoolId);
        LicensePlan plan = request.planCode() != null && !request.planCode().isBlank()
                ? planService.require(request.planCode().trim()) : null;
        Integer seats = request.seats() != null ? request.seats() : plan != null ? plan.getSeats() : null;
        Integer days = request.durationDays() != null ? request.durationDays() : plan != null ? plan.getDurationDays() : null;
        if (seats == null || days == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Choisissez une formule, ou indiquez le nombre de places et la durée");
        }
        BigDecimal price = request.price() != null ? request.price() : plan != null ? plan.getPrice() : BigDecimal.ZERO;
        // À la seconde : la base ne garde que les microsecondes, la date renvoyée doit être celle enregistrée
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant start = request.startsAt() != null ? request.startsAt() : nextStart(schoolId, now);

        SchoolLicense license = new SchoolLicense();
        license.setSchool(school);
        license.setPlan(plan);
        license.setSeats(seats);
        license.setStartsAt(start);
        license.setEndsAt(start.plus(Duration.ofDays(days)));
        license.setPrice(price);
        license.setSource(LicenseSource.MANUAL);
        license.setNote(blankToNull(request.note()));
        licenseRepository.save(license);
        return toDetail(school);
    }

    @Transactional
    public SchoolDetailDto updateLicense(Long licenseId, UpdateLicenseRequest request) {
        SchoolLicense license = licenseRepository.findById(licenseId)
                .orElseThrow(() -> new ResourceNotFoundException("Licence introuvable"));
        if (request.endsAt() != null) {
            if (!request.endsAt().isAfter(license.getStartsAt())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "La fin doit être postérieure au début de la licence");
            }
            license.setEndsAt(request.endsAt());
        }
        if (request.seats() != null) {
            license.setSeats(request.seats());
        }
        if (request.status() != null) {
            license.setStatus(request.status());
        }
        return toDetail(license.getSchool());
    }

    // ---------- outils ----------

    private Instant nextStart(Long schoolId, Instant now) {
        return licenseRepository.findBySchoolIdOrderByStartsAtDesc(schoolId).stream()
                .filter(license -> license.getStatus() == LicenseStatus.ACTIVE && license.getEndsAt().isAfter(now))
                .map(SchoolLicense::getEndsAt)
                .max(Comparator.naturalOrder())
                .orElse(now);
    }

    private School require(Long id) {
        return schoolRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("École introuvable"));
    }

    private SchoolDetailDto toDetail(School school) {
        Instant now = Instant.now();
        List<SchoolLicense> licenses = licenseRepository.findBySchoolIdOrderByStartsAtDesc(school.getId());
        return new SchoolDetailDto(school.getId(), school.getName(), school.getCode(), school.getCity(),
                school.getCountry(), school.getContactEmail(), school.getPhone(), school.getStatus(),
                currentOf(licenses, now), licenses.stream().map(license -> toDto(license, now)).toList(),
                school.getCreatedAt());
    }

    /** Licence en cours (celle qui finit le plus tard si plusieurs se chevauchent), {@code null} si aucune. */
    private static LicenseDto currentOf(List<SchoolLicense> licenses, Instant now) {
        return licenses.stream()
                .filter(license -> license.isCurrent(now))
                .max(Comparator.comparing(SchoolLicense::getEndsAt))
                .map(license -> toDto(license, now))
                .orElse(null);
    }

    private static LicenseDto toDto(SchoolLicense license, Instant now) {
        return new LicenseDto(license.getId(), license.getPlan() != null ? license.getPlan().getCode() : null,
                license.getSeats(), license.getStartsAt(), license.getEndsAt(), license.getPrice(), license.getStatus(),
                license.getSource(), license.getNote(), license.isCurrent(now), license.getCreatedAt());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
