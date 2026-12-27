package com.educa.backend.school;

import java.time.Instant;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.certificate.CertificateService;
import com.educa.backend.certificate.dto.CertifiedCourseDto;
import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ConflictException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.common.pdf.PdfDocuments;
import com.educa.backend.config.EducaProperties;
import com.educa.backend.course.CourseService;
import com.educa.backend.course.GradeLevelService;
import com.educa.backend.enrollment.EnrollmentService;
import com.educa.backend.enrollment.dto.UserEnrollmentDto;
import com.educa.backend.course.dto.GradeLevelDto;
import com.educa.backend.school.dto.CreateStudentRequest;
import com.educa.backend.school.dto.CredentialsPdfRequest;
import com.educa.backend.school.dto.SchoolDashboardDto;
import com.educa.backend.school.dto.StudentCourseDto;
import com.educa.backend.school.dto.StudentCredentialDto;
import com.educa.backend.school.dto.StudentDto;
import com.educa.backend.school.dto.StudentImportResultDto;
import com.educa.backend.school.dto.StudentImportResultDto.LineError;
import com.educa.backend.school.dto.UpdateStudentRequest;
import com.educa.backend.user.UserService;
import com.educa.backend.user.dto.ManagedAccountDto;

/**
 * Élèves d'une école, gérés par son gestionnaire : création (une par une ou import CSV), identifiants
 * « CODE-MATRICULE », mots de passe provisoires, archivage. Chaque élève actif occupe une place de la licence en
 * cours : pas de création ni de réactivation sans place libre ({@code 409}).
 */
@Service
public class SchoolStudentService {

    /** Lettres et chiffres sans caractères ambigus (0/O, 1/l/I) : le mot de passe est recopié à la main. */
    private static final String LETTERS = "abcdefghjkmnpqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final int PASSWORD_LENGTH = 10;
    static final int MAX_IMPORT_ROWS = 2000;

    private final SecureRandom random = new SecureRandom();
    private final SchoolService schoolService;
    private final SchoolStudentRepository repository;
    private final UserService userService;
    private final GradeLevelService gradeLevelService;
    private final PdfDocuments pdfDocuments;
    private final EducaProperties educaProperties;
    private final EnrollmentService enrollmentService;
    private final CertificateService certificateService;
    private final CourseService courseService;

    public SchoolStudentService(SchoolService schoolService, SchoolStudentRepository repository,
            UserService userService, GradeLevelService gradeLevelService, PdfDocuments pdfDocuments,
            EducaProperties educaProperties, EnrollmentService enrollmentService,
            CertificateService certificateService, CourseService courseService) {
        this.enrollmentService = enrollmentService;
        this.certificateService = certificateService;
        this.courseService = courseService;
        this.schoolService = schoolService;
        this.repository = repository;
        this.userService = userService;
        this.gradeLevelService = gradeLevelService;
        this.pdfDocuments = pdfDocuments;
        this.educaProperties = educaProperties;
    }

    /** Élèves de l'école, filtrés (nom, identifiant, matricule ; niveau ; actifs ou archivés), les plus récents d'abord. */
    @Transactional(readOnly = true)
    public Page<StudentDto> list(Long managerId, String q, Long gradeLevelId, Boolean active, Pageable pageable) {
        School school = schoolService.requireManaged(managerId);
        List<SchoolStudent> students = repository.findBySchoolIdOrderByCreatedAtDesc(school.getId()).stream()
                .filter(s -> gradeLevelId == null || s.getGradeLevelId().equals(gradeLevelId))
                .filter(s -> active == null || s.isActive() == active)
                .toList();
        List<StudentDto> dtos = toDtos(students);
        String query = q == null ? "" : StudentCsvParser.normalize(q);
        if (!query.isEmpty()) {
            dtos = dtos.stream().filter(s -> StudentCsvParser.normalize(s.fullName()).contains(query)
                    || StudentCsvParser.normalize(s.username()).contains(query)).toList();
        }
        int from = (int) Math.min(pageable.getOffset(), dtos.size());
        int to = Math.min(from + pageable.getPageSize(), dtos.size());
        return new PageImpl<>(dtos.subList(from, to), pageable, dtos.size());
    }

    @Transactional
    public StudentCredentialDto create(Long managerId, CreateStudentRequest request) {
        School school = schoolService.requireManaged(managerId);
        requireSeats(school, 1);
        GradeLevelDto level = gradeLevelService.requireActive(List.of(request.gradeLevelId())).get(0);
        String matricule = request.matricule() != null ? request.matricule().toUpperCase(Locale.ROOT) : null;
        if (matricule != null && repository.existsBySchoolIdAndMatriculeIgnoreCase(school.getId(), matricule)) {
            throw new ConflictException("Le matricule " + matricule + " est déjà utilisé dans votre école");
        }
        return createOne(school, request.fullName(), level, matricule, new HashSet<>(), managerId);
    }

    /**
     * Import CSV, tout ou rien : chaque ligne est vérifiée (nom, niveau, matricule unique, places de la licence)
     * avant toute création. Avec une erreur, rien n'est créé et toutes les erreurs sont renvoyées.
     */
    @Transactional
    public StudentImportResultDto importCsv(Long managerId, byte[] content) {
        School school = schoolService.requireManaged(managerId);
        List<StudentCsvParser.Row> rows;
        try {
            rows = StudentCsvParser.parse(content);
        } catch (StudentCsvParser.CsvException e) {
            return new StudentImportResultDto(List.of(), List.of(new LineError(0, e.getMessage())));
        }
        if (rows.isEmpty()) {
            return new StudentImportResultDto(List.of(), List.of(new LineError(0, "Aucun élève dans le fichier")));
        }
        if (rows.size() > MAX_IMPORT_ROWS) {
            return new StudentImportResultDto(List.of(), List.of(new LineError(0,
                    "Au plus " + MAX_IMPORT_ROWS + " élèves par fichier")));
        }

        Map<String, GradeLevelDto> levels = levelsByLabel();
        List<LineError> errors = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (StudentCsvParser.Row row : rows) {
            if (row.fullName().isBlank()) {
                errors.add(new LineError(row.line(), "Nom manquant"));
            } else if (row.fullName().length() > 150) {
                errors.add(new LineError(row.line(), "Nom trop long (150 caractères au plus)"));
            }
            if (!levels.containsKey(StudentCsvParser.normalize(row.level()))) {
                errors.add(new LineError(row.line(), row.level().isBlank() ? "Niveau manquant"
                        : "Niveau inconnu : « " + row.level() + " »"));
            }
            if (row.matricule() != null) {
                String m = row.matricule().toUpperCase(Locale.ROOT);
                if (!m.matches("[A-Z0-9]{1,20}")) {
                    errors.add(new LineError(row.line(), "Matricule invalide (1 à 20 lettres ou chiffres) : " + m));
                } else if (!seen.add(m)) {
                    errors.add(new LineError(row.line(), "Matricule en double dans le fichier : " + m));
                } else if (repository.existsBySchoolIdAndMatriculeIgnoreCase(school.getId(), m)) {
                    errors.add(new LineError(row.line(), "Matricule déjà utilisé dans votre école : " + m));
                }
            }
        }
        long free = schoolService.currentSeats(school) - repository.countBySchoolIdAndActiveTrue(school.getId());
        if (rows.size() > free) {
            errors.add(new LineError(0, free <= 0 ? seatsMessage(school)
                    : "Le fichier contient " + rows.size() + " élèves, la licence n'a plus que " + free + " place(s) libre(s)"));
        }
        if (!errors.isEmpty()) {
            errors.sort(Comparator.comparingInt(LineError::line));
            return new StudentImportResultDto(List.of(), errors);
        }

        List<StudentCredentialDto> created = new ArrayList<>();
        for (StudentCsvParser.Row row : rows) {
            created.add(createOne(school, row.fullName(), levels.get(StudentCsvParser.normalize(row.level())),
                    row.matricule() == null ? null : row.matricule().toUpperCase(Locale.ROOT), seen, managerId));
        }
        return new StudentImportResultDto(created, List.of());
    }

    @Transactional
    public StudentDto update(Long managerId, Long studentId, UpdateStudentRequest request) {
        School school = schoolService.requireManaged(managerId);
        SchoolStudent student = require(school, studentId);
        if (request.fullName() != null) {
            if (request.fullName().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Le nom de l'élève est obligatoire");
            }
            userService.renameManaged(student.getUserId(), request.fullName());
        }
        if (request.gradeLevelId() != null && !request.gradeLevelId().equals(student.getGradeLevelId())) {
            student.setGradeLevelId(gradeLevelService.requireActive(List.of(request.gradeLevelId())).get(0).id());
        }
        if (request.active() != null && request.active() != student.isActive()) {
            if (request.active()) {
                requireSeats(school, 1);
            }
            student.setActive(request.active());
        }
        if (request.suspended() != null && request.suspended() != student.isSuspended()) {
            if (!student.isActive() && request.suspended()) {
                throw new ConflictException("Un élève archivé ne peut pas être bloqué");
            }
            student.setSuspended(request.suspended());
            student.setSuspendedAt(request.suspended() ? Instant.now() : null);
            student.setSuspensionReason(request.suspended() ? blankToNull(request.suspensionReason()) : null);
        } else if (request.suspensionReason() != null && student.isSuspended()) {
            student.setSuspensionReason(blankToNull(request.suspensionReason()));
        }
        // Le compte n'est ouvert que pour un élève actif et non bloqué ; le fermer coupe aussi les sessions en cours
        userService.setManagedEnabled(student.getUserId(), student.isActive() && !student.isSuspended());
        return toDtos(List.of(student)).get(0);
    }

    /** Nouveau mot de passe provisoire (élève qui a oublié le sien) ; ses sessions sont fermées. */
    @Transactional
    public StudentCredentialDto resetPassword(Long managerId, Long studentId) {
        School school = schoolService.requireManaged(managerId);
        SchoolStudent student = require(school, studentId);
        String password = newPassword();
        userService.resetManagedPassword(student.getUserId(), password);
        return new StudentCredentialDto(toDtos(List.of(student)).get(0), password);
    }

    /** Fiches à distribuer : une par élève (nom, niveau, identifiant, mot de passe provisoire, adresse de connexion). */
    @Transactional(readOnly = true)
    public byte[] credentialsPdf(Long managerId, CredentialsPdfRequest request, String requestedLang) {
        School school = schoolService.requireManaged(managerId);
        Map<Long, String> passwords = request.students().stream()
                .collect(Collectors.toMap(CredentialsPdfRequest.Entry::id, CredentialsPdfRequest.Entry::password,
                        (a, b) -> b, java.util.LinkedHashMap::new));
        List<SchoolStudent> students = new ArrayList<>();
        for (Long id : passwords.keySet()) {
            students.add(require(school, id));
        }
        String lang = pdfDocuments.resolveLang(requestedLang, userService.getById(managerId).preferredLanguage());
        StringBuilder cards = new StringBuilder();
        for (StudentDto s : toDtos(students)) {
            cards.append("""
                    <div class="card">
                      <div class="school">%s</div>
                      <div class="name">%s</div>
                      <div class="level">%s</div>
                      <table>
                        <tr><td class="label">%s</td><td class="value">%s</td></tr>
                        <tr><td class="label">%s</td><td class="value">%s</td></tr>
                      </table>
                      <div class="hint">%s</div>
                    </div>
                    """.formatted(PdfDocuments.escape(school.getName()), PdfDocuments.escape(s.fullName()),
                    PdfDocuments.escape(s.gradeLevel() != null ? s.gradeLevel().name() : ""),
                    pdfDocuments.text("credentials.username", lang), PdfDocuments.escape(s.username()),
                    pdfDocuments.text("credentials.password", lang), PdfDocuments.escape(passwords.get(s.id())),
                    pdfDocuments.text("credentials.hint", lang,
                            PdfDocuments.escape(educaProperties.publicBaseUrl() + "/login"))));
        }
        String html = """
                <html lang="%s"><head><meta charset="utf-8"/><style>
                  @page { size: A4; margin: 14mm; }
                  body { font-family: '%s'; color: #1f2937; font-size: 11px; }
                  h1 { font-size: 16px; color: #2563eb; margin: 0 0 4px; }
                  .intro { color: #6b7280; margin: 0 0 12px; }
                  .card { display: inline-block; width: 47%%; margin: 0 1%% 10px 0; padding: 10px 12px; vertical-align: top;
                          border: 1px dashed #9ca3af; border-radius: 6px; page-break-inside: avoid; }
                  .school { color: #6b7280; font-size: 9px; text-transform: uppercase; }
                  .name { font-size: 13px; font-weight: bold; margin-top: 2px; }
                  .level { color: #2563eb; margin-bottom: 6px; }
                  table { border-collapse: collapse; }
                  td { padding: 2px 8px 2px 0; }
                  .label { color: #6b7280; }
                  .value { font-family: 'DejaVu Sans Mono', monospace; font-size: 13px; font-weight: bold; }
                  .hint { margin-top: 6px; color: #6b7280; font-size: 9px; }
                </style></head><body>
                <h1>%s</h1>
                <p class="intro">%s</p>
                %s
                </body></html>
                """.formatted(lang, PdfDocuments.FONT_FAMILY,
                pdfDocuments.text("credentials.title", lang, PdfDocuments.escape(school.getName())),
                pdfDocuments.text("credentials.intro", lang), cards);
        return pdfDocuments.render(html);
    }

    // ---------- outils ----------

    private StudentCredentialDto createOne(School school, String fullName, GradeLevelDto level, String matricule,
            Set<String> reserved, Long managerId) {
        String finalMatricule = matricule != null ? matricule : nextMatricule(school, reserved);
        reserved.add(finalMatricule);
        String username = school.getCode() + "-" + finalMatricule;
        String password = newPassword();
        Long userId = userService.createManagedAccount(fullName, username, password,
                userService.getById(managerId).preferredLanguage());
        SchoolStudent student = new SchoolStudent();
        student.setSchool(school);
        student.setUserId(userId);
        student.setMatricule(finalMatricule);
        student.setGradeLevelId(level.id());
        repository.save(student);
        return new StudentCredentialDto(new StudentDto(student.getId(), fullName.trim(), username, finalMatricule,
                level, true, true, student.getCreatedAt(), 0, 0, 0, false, null, null), password);
    }

    /** Numéro attribué automatiquement (« 0001 », « 0002 »…), en sautant ceux déjà pris. */
    private String nextMatricule(School school, Set<String> reserved) {
        long n = repository.countBySchoolId(school.getId()) + 1;
        while (true) {
            String candidate = String.format("%04d", n++);
            if (!reserved.contains(candidate)
                    && !repository.existsBySchoolIdAndMatriculeIgnoreCase(school.getId(), candidate)) {
                return candidate;
            }
        }
    }

    private void requireSeats(School school, int needed) {
        int seats = schoolService.currentSeats(school);
        if (repository.countBySchoolIdAndActiveTrue(school.getId()) + needed > seats) {
            throw new ConflictException(seatsMessage(school));
        }
    }

    private String seatsMessage(School school) {
        return schoolService.currentSeats(school) == 0
                ? "Aucune licence en cours : commencez l'essai gratuit ou choisissez une formule"
                : "Toutes les places de la licence sont occupées : archivez des élèves ou passez à une formule supérieure";
    }

    /** Niveaux actifs, retrouvés par code (« 6E ») ou par nom (« 6e », « Terminale »), sans accents ni casse. */
    private Map<String, GradeLevelDto> levelsByLabel() {
        Map<String, GradeLevelDto> map = new java.util.HashMap<>();
        for (GradeLevelDto level : gradeLevelService.listActive()) {
            map.put(StudentCsvParser.normalize(level.code()), level);
            map.putIfAbsent(StudentCsvParser.normalize(level.name()), level);
        }
        return map;
    }

    private SchoolStudent require(School school, Long studentId) {
        return repository.findByIdAndSchoolId(studentId, school.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Élève introuvable"));
    }

    private List<StudentDto> toDtos(List<SchoolStudent> students) {
        if (students.isEmpty()) {
            return List.of();
        }
        Map<Long, ManagedAccountDto> accounts = userService
                .managedAccounts(students.stream().map(SchoolStudent::getUserId).toList());
        List<Long> userIds = students.stream().map(SchoolStudent::getUserId).toList();
        Map<Long, List<UserEnrollmentDto>> enrollments = enrollmentService.enrollmentsOf(userIds).stream()
                .collect(Collectors.groupingBy(UserEnrollmentDto::userId));
        Map<Long, Long> certificates = certificateService.certifiedCourses(userIds).stream()
                .collect(Collectors.groupingBy(CertifiedCourseDto::userId, Collectors.counting()));
        Map<Long, GradeLevelDto> levels = gradeLevelService
                .byIds(students.stream().map(SchoolStudent::getGradeLevelId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(GradeLevelDto::id, Function.identity()));
        return students.stream().map(s -> {
            ManagedAccountDto account = accounts.get(s.getUserId());
            List<UserEnrollmentDto> mine = enrollments.getOrDefault(s.getUserId(), List.of());
            return new StudentDto(s.getId(), account != null ? account.fullName() : "—",
                    account != null ? account.username() : null, s.getMatricule(), levels.get(s.getGradeLevelId()),
                    s.isActive(), account != null && account.mustChangePassword(), s.getCreatedAt(), mine.size(),
                    average(mine), certificates.getOrDefault(s.getUserId(), 0L).intValue(), s.isSuspended(),
                    s.getSuspensionReason(), s.getSuspendedAt());
        }).toList();
    }

    /** Cours suivis par un élève de l'école, avec sa progression. */
    @Transactional(readOnly = true)
    public List<StudentCourseDto> courses(Long managerId, Long studentId) {
        SchoolStudent student = require(schoolService.requireManaged(managerId), studentId);
        Set<Long> certified = certificateService.certifiedCourses(List.of(student.getUserId())).stream()
                .map(CertifiedCourseDto::courseId).collect(Collectors.toSet());
        return enrollmentService.enrollmentsOf(List.of(student.getUserId())).stream()
                .sorted(Comparator.comparing(UserEnrollmentDto::enrolledAt).reversed())
                .map(e -> {
                    var course = courseService.summary(e.courseId());
                    return new StudentCourseDto(e.courseId(), course.slug(), course.title(), e.progressPercent(),
                            e.completed(), certified.contains(e.courseId()), e.enrolledAt());
                }).toList();
    }

    /** Tableau de bord : totaux, par niveau et par cours (élèves actifs). */
    @Transactional(readOnly = true)
    public SchoolDashboardDto dashboard(Long managerId) {
        School school = schoolService.requireManaged(managerId);
        List<SchoolStudent> students = repository.findBySchoolIdOrderByCreatedAtDesc(school.getId()).stream()
                .filter(SchoolStudent::isActive).toList();
        List<Long> userIds = students.stream().map(SchoolStudent::getUserId).toList();
        Map<Long, Long> levelOf = students.stream()
                .collect(Collectors.toMap(SchoolStudent::getUserId, SchoolStudent::getGradeLevelId));
        List<UserEnrollmentDto> enrollments = enrollmentService.enrollmentsOf(userIds);
        List<CertifiedCourseDto> certificates = certificateService.certifiedCourses(userIds);
        Map<Long, ManagedAccountDto> accounts = userIds.isEmpty() ? Map.of() : userService.managedAccounts(userIds);

        Map<Long, GradeLevelDto> levels = gradeLevelService.byIds(Set.copyOf(levelOf.values())).stream()
                .collect(Collectors.toMap(GradeLevelDto::id, Function.identity()));
        List<SchoolDashboardDto.LevelStats> byLevel = levels.values().stream()
                .sorted(Comparator.comparingInt(GradeLevelDto::position))
                .map(level -> {
                    List<UserEnrollmentDto> e = enrollments.stream()
                            .filter(x -> level.id().equals(levelOf.get(x.userId()))).toList();
                    return new SchoolDashboardDto.LevelStats(level,
                            levelOf.values().stream().filter(level.id()::equals).count(), e.size(), average(e),
                            certificates.stream().filter(c -> level.id().equals(levelOf.get(c.userId()))).count());
                }).toList();
        List<SchoolDashboardDto.CourseStats> byCourse = enrollments.stream()
                .collect(Collectors.groupingBy(UserEnrollmentDto::courseId)).entrySet().stream()
                .map(entry -> {
                    var course = courseService.summary(entry.getKey());
                    return new SchoolDashboardDto.CourseStats(entry.getKey(), course.slug(), course.title(),
                            entry.getValue().size(), average(entry.getValue()),
                            certificates.stream().filter(c -> c.courseId().equals(entry.getKey())).count());
                })
                .sorted(Comparator.comparingLong(SchoolDashboardDto.CourseStats::enrollments).reversed())
                .toList();
        long signedIn = accounts.values().stream().filter(a -> !a.mustChangePassword()).count();
        return new SchoolDashboardDto(students.size(), signedIn, enrollments.size(),
                enrollments.stream().filter(UserEnrollmentDto::completed).count(), certificates.size(),
                average(enrollments), byLevel, byCourse);
    }

    private static int average(List<UserEnrollmentDto> enrollments) {
        return enrollments.isEmpty() ? 0 : (int) Math.round(enrollments.stream()
                .mapToInt(UserEnrollmentDto::progressPercent).average().orElse(0));
    }

    private String newPassword() {
        char[] chars = new char[PASSWORD_LENGTH];
        String all = LETTERS + DIGITS;
        for (int i = 0; i < PASSWORD_LENGTH; i++) {
            chars[i] = all.charAt(random.nextInt(all.length()));
        }
        // Règle des mots de passe : au moins une lettre et un chiffre
        chars[random.nextInt(PASSWORD_LENGTH / 2)] = LETTERS.charAt(random.nextInt(LETTERS.length()));
        chars[PASSWORD_LENGTH / 2 + random.nextInt(PASSWORD_LENGTH / 2)] = DIGITS.charAt(random.nextInt(DIGITS.length()));
        return new String(chars);
    }

    /** Archive tous les élèves actifs d'une école (licence transférée) : comptes fermés, progression gardée. */
    @Transactional
    public int archiveAll(Long schoolId) {
        int count = 0;
        for (SchoolStudent student : repository.findBySchoolIdOrderByCreatedAtDesc(schoolId)) {
            if (student.isActive()) {
                student.setActive(false);
                userService.setManagedEnabled(student.getUserId(), false);
                count++;
            }
        }
        return count;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
