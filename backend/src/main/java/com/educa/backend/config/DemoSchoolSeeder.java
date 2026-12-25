package com.educa.backend.config;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.educa.backend.course.Chapter;
import com.educa.backend.course.Content;
import com.educa.backend.course.Course;
import com.educa.backend.course.CourseRepository;
import com.educa.backend.course.GradeLevelService;
import com.educa.backend.course.dto.GradeLevelDto;
import com.educa.backend.enrollment.EnrollmentService;
import com.educa.backend.school.SchoolRepository;
import com.educa.backend.school.SchoolService;
import com.educa.backend.school.SchoolStudentService;
import com.educa.backend.school.dto.CreateLicenseRequest;
import com.educa.backend.school.dto.CreateStudentRequest;
import com.educa.backend.school.dto.SchoolDetailDto;
import com.educa.backend.school.dto.SchoolRequest;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;

/**
 * Démo du module « Écoles » (profil {@code dev}) : cours ouverts aux écoles par niveau, une école avec son
 * gestionnaire ({@code ecole@educa.dev}), une licence « Classe » payée (part des formateurs visible dans « Mes ventes »)
 * et cinq élèves ({@code LUMIERE-001} à {@code LUMIERE-005}, mot de passe {@code password123}) inscrits à des cours
 * avec une progression partielle. {@code LUMIERE-004} garde son mot de passe provisoire à changer, pour montrer ce
 * parcours. Rejoué seulement si l'école n'existe pas encore ; un cours déjà réglé pour les écoles n'est pas modifié.
 */
@Component
@Profile("dev")
class DemoSchoolSeeder {

    private static final Logger log = LoggerFactory.getLogger(DemoSchoolSeeder.class);
    static final String SCHOOL_CODE = "LUMIERE";
    static final String MANAGER_EMAIL = "ecole@educa.dev";

    /** Cours ouverts aux écoles → niveaux. */
    private static final Map<String, List<String>> OPEN_COURSES = Map.of(
            "python-apprendre-a-programmer-par-la-pratique", List.of("3E", "2NDE", "1RE", "TLE"),
            "developpement-web-html-css-javascript", List.of("3E", "2NDE", "1RE"),
            "cybersecurite-proteger-ses-comptes-et-ses-donnees", List.of("4E", "3E", "2NDE"),
            "excel-tableaux-formules-et-graphiques", List.of("2NDE", "1RE", "TLE"),
            "espagnol-debutant-se-debrouiller-en-voyage", List.of("4E", "3E", "2NDE"),
            "budget-personnel-reprendre-le-controle-de-son-argent", List.of("1RE", "TLE"),
            "anglais-professionnel-reunions-e-mails-presentations", List.of("TLE"));

    /** Élèves : nom, niveau, matricule, cours suivis → nombre de contenus terminés. */
    private record StudentSpec(String name, String level, String matricule, Map<String, Integer> progress) {
    }

    private static final List<StudentSpec> STUDENTS = List.of(
            new StudentSpec("Fatou Sow", "3E", "001", Map.of(
                    "python-apprendre-a-programmer-par-la-pratique", 4,
                    "cybersecurite-proteger-ses-comptes-et-ses-donnees", 2)),
            new StudentSpec("Ibrahima Fall", "3E", "002", Map.of("developpement-web-html-css-javascript", 1)),
            new StudentSpec("Mariama Diop", "2NDE", "003", Map.of(
                    "python-apprendre-a-programmer-par-la-pratique", 2,
                    "excel-tableaux-formules-et-graphiques", 3)),
            new StudentSpec("Cheikh Ba", "2NDE", "004", Map.of()),
            new StudentSpec("Awa Ndiaye", "TLE", "005", Map.of(
                    "budget-personnel-reprendre-le-controle-de-son-argent", 6)));

    private final CourseRepository courseRepository;
    private final GradeLevelService gradeLevelService;
    private final SchoolRepository schoolRepository;
    private final SchoolService schoolService;
    private final SchoolStudentService studentService;
    private final EnrollmentService enrollmentService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    DemoSchoolSeeder(CourseRepository courseRepository, GradeLevelService gradeLevelService,
            SchoolRepository schoolRepository, SchoolService schoolService, SchoolStudentService studentService,
            EnrollmentService enrollmentService, UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.courseRepository = courseRepository;
        this.gradeLevelService = gradeLevelService;
        this.schoolRepository = schoolRepository;
        this.schoolService = schoolService;
        this.studentService = studentService;
        this.enrollmentService = enrollmentService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** @param manager compte du gestionnaire, déjà créé (le rôle SCHOOL_ADMIN lui est donné ici) */
    void seed(User manager) {
        Map<String, Long> levels = gradeLevelService.listActive().stream()
                .collect(Collectors.toMap(GradeLevelDto::code, GradeLevelDto::id, (a, b) -> a));
        Map<String, Course> courses = courseRepository.findAll().stream()
                .filter(c -> OPEN_COURSES.containsKey(c.getSlug()))
                .collect(Collectors.toMap(Course::getSlug, Function.identity()));
        OPEN_COURSES.forEach((slug, codes) -> {
            Course course = courses.get(slug);
            if (course != null && !course.isSchoolEligible()) {
                course.setSchoolEligible(true);
                course.setSchoolAccessConfirmed(true);
                course.getGradeLevelIds().addAll(codes.stream().map(levels::get).collect(Collectors.toSet()));
                courseRepository.save(course);
            }
        });

        if (schoolRepository.existsByCodeIgnoreCase(SCHOOL_CODE)) {
            return;
        }
        SchoolDetailDto school = schoolService.create(new SchoolRequest("Collège Lumière de Dakar", SCHOOL_CODE,
                "Dakar", "SN", MANAGER_EMAIL, "+221 33 800 00 00"));
        schoolService.setManager(school.id(), manager.getEmail());
        schoolService.addLicense(school.id(), new CreateLicenseRequest("CLASS", null, null, null,
                new BigDecimal("149.00"), "Licence de démonstration"));

        for (StudentSpec spec : STUDENTS) {
            String username = studentService.create(manager.getId(),
                    new CreateStudentRequest(spec.name(), levels.get(spec.level()), spec.matricule()))
                    .student().username();
            User account = userRepository.findByUsernameIgnoreCase(username).orElseThrow();
            account.setPasswordHash(passwordEncoder.encode("password123"));
            account.setMustChangePassword("004".equals(spec.matricule()));
            spec.progress().forEach((slug, done) -> {
                Course course = courses.get(slug);
                enrollmentService.enroll(account.getId(), course.getId());
                course.getChapters().stream().map(Chapter::getContents).flatMap(List::stream)
                        .limit(done).map(Content::getId)
                        .forEach(contentId -> enrollmentService.completeContent(account.getId(), contentId));
            });
        }
        log.info("Démo écoles : école {} ({} élèves, gestionnaire {})", SCHOOL_CODE, STUDENTS.size(), MANAGER_EMAIL);
    }

}
