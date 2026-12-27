package com.educa.backend.school;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.web.PageResponse;
import com.educa.backend.school.dto.AdminLicenseDto;
import com.educa.backend.school.dto.LicenseRegistrySummary;

/**
 * Registre des licences pour l'administration : licences en cours, qui se terminent bientôt, programmées, terminées
 * (renouvelées ou non). Calculé en mémoire : quelques centaines de licences au plus.
 */
@Service
public class LicenseRegistryService {

    static final Duration EXPIRING_WITHIN = Duration.ofDays(30);

    private final SchoolLicenseRepository licenses;
    private final SchoolStudentRepository students;

    public LicenseRegistryService(SchoolLicenseRepository licenses, SchoolStudentRepository students) {
        this.licenses = licenses;
        this.students = students;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminLicenseDto> list(LicensePhase phase, String q, int page, int size) {
        Instant now = Instant.now();
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<SchoolLicense> all = licenses.findAll();
        Map<Long, List<SchoolLicense>> bySchool = all.stream()
                .collect(Collectors.groupingBy(license -> license.getSchool().getId()));
        Map<Long, Long> used = new HashMap<>();

        List<AdminLicenseDto> rows = all.stream()
                .map(license -> toDto(license, phaseOf(license, bySchool.get(license.getSchool().getId()), now), now,
                        used))
                .filter(row -> phase == null || row.phase() == phase)
                .filter(row -> needle.isEmpty() || row.schoolName().toLowerCase(Locale.ROOT).contains(needle)
                        || row.schoolCode().toLowerCase(Locale.ROOT).contains(needle))
                .sorted(order(phase))
                .toList();
        int from = Math.min(page * size, rows.size());
        int to = Math.min(from + size, rows.size());
        return PageResponse.of(new PageImpl<>(rows.subList(from, to), PageRequest.of(page, size), rows.size()));
    }

    @Transactional(readOnly = true)
    public LicenseRegistrySummary summary() {
        Instant now = Instant.now();
        Map<Long, List<SchoolLicense>> bySchool = licenses.findAll().stream()
                .collect(Collectors.groupingBy(license -> license.getSchool().getId()));
        long withLicense = 0, expiring = 0, lapsed = 0, upcoming = 0, seatsSold = 0, seatsUsed = 0;
        BigDecimal revenue = BigDecimal.ZERO;
        Instant yearAgo = now.minus(Duration.ofDays(365));
        for (Map.Entry<Long, List<SchoolLicense>> entry : bySchool.entrySet()) {
            List<SchoolLicense> list = entry.getValue();
            boolean current = false;
            boolean lapsedSchool = false;
            for (SchoolLicense license : list) {
                LicensePhase phase = phaseOf(license, list, now);
                switch (phase) {
                    case CURRENT, EXPIRING -> current = true;
                    case UPCOMING -> upcoming++;
                    case LAPSED -> lapsedSchool = true;
                    default -> { }
                }
                if (phase == LicensePhase.EXPIRING) {
                    expiring++;
                }
                if (license.getSource() == LicenseSource.PAYMENT && license.getCreatedAt() != null
                        && license.getCreatedAt().isAfter(yearAgo)) {
                    revenue = revenue.add(license.getPrice());
                }
            }
            if (current) {
                withLicense++;
                SchoolLicense biggest = list.stream().filter(l -> l.isCurrent(now))
                        .max(Comparator.comparingInt(SchoolLicense::getSeats)).orElseThrow();
                seatsSold += biggest.getSeats();
                seatsUsed += students.countBySchoolIdAndActiveTrue(entry.getKey());
            } else if (lapsedSchool) {
                lapsed++;
            }
        }
        return new LicenseRegistrySummary(withLicense, expiring, lapsed, upcoming, seatsSold, seatsUsed, revenue);
    }

    /** Situation d'une licence parmi celles de son école. */
    static LicensePhase phaseOf(SchoolLicense license, List<SchoolLicense> schoolLicenses, Instant now) {
        if (license.getStatus() != LicenseStatus.ACTIVE) {
            return LicensePhase.SUSPENDED;
        }
        if (now.isBefore(license.getStartsAt())) {
            return LicensePhase.UPCOMING;
        }
        if (now.isBefore(license.getEndsAt())) {
            return license.getEndsAt().isBefore(now.plus(EXPIRING_WITHIN)) ? LicensePhase.EXPIRING : LicensePhase.CURRENT;
        }
        boolean followed = schoolLicenses.stream().anyMatch(other -> other != license
                && other.getStatus() == LicenseStatus.ACTIVE && other.getEndsAt().isAfter(license.getEndsAt()));
        return followed ? LicensePhase.RENEWED : LicensePhase.LAPSED;
    }

    private AdminLicenseDto toDto(SchoolLicense license, LicensePhase phase, Instant now, Map<Long, Long> used) {
        School school = license.getSchool();
        long usedSeats = used.computeIfAbsent(school.getId(), students::countBySchoolIdAndActiveTrue);
        long daysLeft = Duration.between(now, license.getEndsAt()).toDays();
        return new AdminLicenseDto(license.getId(), school.getId(), school.getName(), school.getCode(),
                license.getPlan() != null ? license.getPlan().getCode() : null, license.getSeats(), usedSeats,
                license.getStartsAt(), license.getEndsAt(), daysLeft, license.getPrice(), license.getSource(), phase);
    }

    /** Ce qui demande une action d'abord : fin la plus proche pour les licences en cours, la plus récente sinon. */
    private static Comparator<AdminLicenseDto> order(LicensePhase phase) {
        if (phase == LicensePhase.CURRENT || phase == LicensePhase.EXPIRING || phase == LicensePhase.UPCOMING) {
            return Comparator.comparing(AdminLicenseDto::endsAt);
        }
        return Comparator.comparing(AdminLicenseDto::endsAt).reversed();
    }
}
