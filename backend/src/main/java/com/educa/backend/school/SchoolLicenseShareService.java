package com.educa.backend.school;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.enrollment.EnrollmentService;
import com.educa.backend.enrollment.dto.UserEnrollmentDto;
import com.educa.backend.payment.SchoolLicenseShareProvider;

/**
 * Part des formateurs : une fraction du prix de chaque licence payée ({@code educa.schools.instructor-share},
 * 50 % par défaut) forme une enveloppe partagée à parts égales entre les inscriptions faites grâce à cette licence
 * pendant sa période — donc entre les cours au prorata de leurs inscriptions. Arrondi au centime inférieur : la
 * somme des parts ne dépasse jamais l'enveloppe.
 */
@Service
public class SchoolLicenseShareService implements SchoolLicenseShareProvider {

    private final SchoolLicenseRepository licenseRepository;
    private final SchoolStudentRepository studentRepository;
    private final EnrollmentService enrollmentService;
    private final BigDecimal instructorShare;

    public SchoolLicenseShareService(SchoolLicenseRepository licenseRepository,
            SchoolStudentRepository studentRepository, EnrollmentService enrollmentService,
            @Value("${educa.schools.instructor-share:0.5}") BigDecimal instructorShare) {
        this.licenseRepository = licenseRepository;
        this.studentRepository = studentRepository;
        this.enrollmentService = enrollmentService;
        this.instructorShare = instructorShare;
    }

    @Override
    @Transactional(readOnly = true)
    public List<LicenseShare> sharesFor(Set<Long> courseIds) {
        List<LicenseShare> shares = new ArrayList<>();
        Map<Long, List<UserEnrollmentDto>> bySchool = new HashMap<>();
        for (SchoolLicense license : licenseRepository.findByPriceGreaterThan(BigDecimal.ZERO)) {
            School school = license.getSchool();
            List<UserEnrollmentDto> enrollments = bySchool.computeIfAbsent(school.getId(), id -> enrollmentService
                    .enrollmentsOf(studentRepository.findBySchoolIdOrderByCreatedAtDesc(id).stream()
                            .map(SchoolStudent::getUserId).toList())
                    .stream().filter(UserEnrollmentDto::viaSchool).toList());
            List<UserEnrollmentDto> during = enrollments.stream()
                    .filter(e -> !e.enrolledAt().isBefore(license.getStartsAt())
                            && e.enrolledAt().isBefore(license.getEndsAt()))
                    .toList();
            if (during.isEmpty()) {
                continue;
            }
            BigDecimal perEnrollment = license.getPrice().multiply(instructorShare)
                    .divide(BigDecimal.valueOf(during.size()), 2, RoundingMode.DOWN);
            Map<Long, Long> perCourse = during.stream()
                    .collect(Collectors.groupingBy(UserEnrollmentDto::courseId, Collectors.counting()));
            perCourse.forEach((courseId, count) -> {
                if (courseIds.contains(courseId)) {
                    shares.add(new LicenseShare(license.getId(), courseId, school.getName(), count.intValue(),
                            perEnrollment.multiply(BigDecimal.valueOf(count)), "EUR", license.getStartsAt()));
                }
            });
        }
        return shares;
    }
}
