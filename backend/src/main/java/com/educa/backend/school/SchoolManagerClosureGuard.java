package com.educa.backend.school;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.user.AccountClosureGuard;

/**
 * Un gestionnaire ne supprime pas son compte en laissant sans responsable une école qui a encore une licence ou des
 * élèves : passation ou transfert de la licence d'abord. Une école sans licence ni élève actif ne bloque pas.
 */
@Component
class SchoolManagerClosureGuard implements AccountClosureGuard {

    private final SchoolRepository schools;
    private final SchoolLicenseRepository licenses;
    private final SchoolStudentRepository students;

    SchoolManagerClosureGuard(SchoolRepository schools, SchoolLicenseRepository licenses,
            SchoolStudentRepository students) {
        this.schools = schools;
        this.licenses = licenses;
        this.students = students;
    }

    @Override
    @Transactional(readOnly = true)
    public String blockingReason(Long userId) {
        java.time.Instant now = java.time.Instant.now();
        return schools.findByManagerUserId(userId)
                .filter(school -> students.countBySchoolIdAndActiveTrue(school.getId()) > 0
                        || licenses.findBySchoolIdOrderByStartsAtDesc(school.getId()).stream().anyMatch(
                                license -> license.getStatus() == LicenseStatus.ACTIVE && license.getEndsAt().isAfter(now)))
                .map(school -> "Vous gérez l'école « " + school.getName() + " » : transmettez d'abord sa gestion à une "
                        + "autre personne (Mon école → Transmettre la gestion), ou demandez le transfert de sa licence")
                .orElse(null);
    }
}
