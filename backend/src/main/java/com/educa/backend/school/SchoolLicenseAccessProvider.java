package com.educa.backend.school;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.course.CourseService;
import com.educa.backend.course.GradeLevelService;
import com.educa.backend.enrollment.SchoolLicenseAccess;
import com.educa.backend.school.dto.SchoolCoursesDto;

/**
 * Accès d'un élève aux cours de sa licence : cours ouverts à son niveau, tant que la licence de son école est en
 * cours, que l'école est active et que l'élève n'est pas archivé.
 */
@Component
public class SchoolLicenseAccessProvider implements SchoolLicenseAccess {

    private final SchoolStudentRepository studentRepository;
    private final SchoolService schoolService;
    private final CourseService courseService;
    private final GradeLevelService gradeLevelService;

    public SchoolLicenseAccessProvider(SchoolStudentRepository studentRepository, SchoolService schoolService,
            CourseService courseService, GradeLevelService gradeLevelService) {
        this.studentRepository = studentRepository;
        this.schoolService = schoolService;
        this.courseService = courseService;
        this.gradeLevelService = gradeLevelService;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Decision> decide(Long userId, Long courseId) {
        return studentRepository.findByUserId(userId).map(student -> {
            if (!courseService.isOpenToSchoolLevel(courseId, student.getGradeLevelId())) {
                return Decision.NOT_INCLUDED;
            }
            return licenseActive(student) ? Decision.INCLUDED : Decision.LICENSE_INACTIVE;
        });
    }

    /** Cours du niveau de l'élève ({@code 404} si le compte n'est pas un élève d'école). */
    @Transactional(readOnly = true)
    public SchoolCoursesDto coursesFor(Long userId, String displayLanguage) {
        SchoolStudent student = studentRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Ce compte n'est pas un compte élève d'une école"));
        School school = student.getSchool();
        return new SchoolCoursesDto(school.getName(),
                gradeLevelService.byIds(List.of(student.getGradeLevelId())).stream().findFirst().orElse(null),
                licenseActive(student),
                schoolService.currentLicense(school).map(SchoolLicense::getEndsAt).orElse(null),
                courseService.schoolCatalog(student.getGradeLevelId(), displayLanguage));
    }

    private boolean licenseActive(SchoolStudent student) {
        School school = student.getSchool();
        return student.isActive() && school.getStatus() == SchoolStatus.ACTIVE
                && schoolService.currentLicense(school).isPresent();
    }
}
