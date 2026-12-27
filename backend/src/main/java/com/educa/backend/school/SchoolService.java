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

import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ConflictException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.payment.PaymentService;
import com.educa.backend.payment.SchoolLicensePaidEvent;
import com.educa.backend.payment.dto.CheckoutResponse;
import com.educa.backend.payment.dto.SchoolLicenseCheckout;
import com.educa.backend.school.dto.CreateLicenseRequest;
import com.educa.backend.school.dto.LicenseDto;
import com.educa.backend.school.dto.MySchoolDto;
import com.educa.backend.school.dto.SchoolDetailDto;
import com.educa.backend.school.dto.SchoolRequest;
import com.educa.backend.school.dto.SchoolSummaryDto;
import com.educa.backend.school.dto.UpdateLicenseRequest;
import com.educa.backend.school.dto.UpdateSchoolRequest;
import com.educa.backend.user.RoleName;
import com.educa.backend.user.UserService;
import com.educa.backend.user.dto.UserDto;

/** Écoles et licences : administration, et espace du gestionnaire de l'école (inscription, essai, paiement). */
@Service
public class SchoolService {

    /** Entre licences qui se chevauchent (montée de formule) : la plus grande, puis celle qui finit le plus tard. */
    private static final Comparator<SchoolLicense> CURRENT_FIRST =
            Comparator.comparingInt(SchoolLicense::getSeats).thenComparing(SchoolLicense::getEndsAt);

    private final SchoolRepository schoolRepository;
    private final SchoolLicenseRepository licenseRepository;
    private final LicensePlanService planService;
    private final UserService userService;
    private final PaymentService paymentService;
    private final SchoolStudentRepository studentRepository;

    private final org.springframework.context.ApplicationEventPublisher events;
    private final com.educa.backend.notification.NotificationService notifications;

    public SchoolService(SchoolRepository schoolRepository, SchoolLicenseRepository licenseRepository,
            LicensePlanService planService, UserService userService, PaymentService paymentService,
            SchoolStudentRepository studentRepository, org.springframework.context.ApplicationEventPublisher events,
            com.educa.backend.notification.NotificationService notifications) {
        this.notifications = notifications;
        this.events = events;
        this.studentRepository = studentRepository;
        this.schoolRepository = schoolRepository;
        this.licenseRepository = licenseRepository;
        this.planService = planService;
        this.userService = userService;
        this.paymentService = paymentService;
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
        return toDetail(newSchool(request));
    }

    private School newSchool(SchoolRequest request) {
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
        return schoolRepository.save(school);
    }

    /** Désigne le gestionnaire d'une école ; le précédent, s'il y en avait un, n'y a plus accès. */
    @Transactional
    public SchoolDetailDto setManager(Long schoolId, String email) {
        School school = require(schoolId);
        Long userId = userService.findActiveIdByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Aucun compte actif avec cet email"));
        schoolRepository.findByManagerUserId(userId)
                .filter(other -> !other.getId().equals(schoolId))
                .ifPresent(other -> {
                    throw new ConflictException("Ce compte gère déjà l'école « " + other.getName() + " »");
                });
        Long previous = school.getManagerUserId();
        school.setManagerUserId(userId);
        userService.grantRole(userId, RoleName.SCHOOL_ADMIN);
        if (previous != null && !previous.equals(userId)) {
            userService.revokeRole(previous, RoleName.SCHOOL_ADMIN);
        }
        if (licenseRepository.existsBySchoolId(schoolId)) {
            events.publishEvent(new SchoolLicenseActivatedEvent(schoolId, userId));
        }
        return toDetail(school);
    }

    // ---------- espace du gestionnaire ----------

    /**
     * Passation : le gestionnaire transmet la gestion de son école à un autre compte (licence, élèves et historique
     * restent attachés à l'école). Il perd son rôle de gestionnaire et peut ensuite supprimer son compte.
     */
    @Transactional
    public void handOver(Long userId, String email, String password) {
        School school = requireManaged(userId);
        userService.requirePassword(userId, password);
        Long next = userService.findActiveIdByEmail(email).orElseThrow(() -> new ResourceNotFoundException(
                "Aucun compte actif avec cet email : la personne doit d'abord créer un compte Omnia"));
        if (next.equals(userId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Indiquez le compte d'une autre personne");
        }
        userService.forbidManagedAccount(next, "Un compte élève ne peut pas gérer une école");
        schoolRepository.findByManagerUserId(next).ifPresent(other -> {
            throw new ConflictException("Ce compte gère déjà l'école « " + other.getName() + " »");
        });
        school.setManagerUserId(next);
        userService.grantRole(next, RoleName.SCHOOL_ADMIN);
        userService.revokeRole(userId, RoleName.SCHOOL_ADMIN);
        notifications.notify(next, com.educa.backend.notification.NotificationType.SCHOOL_HANDOVER, school.getName(),
                null, "/my-school");
    }

    /**
     * Inscription d'une école par un utilisateur connecté, qui en devient le gestionnaire (rôle SCHOOL_ADMIN).
     * L'école n'a pas encore de licence : essai gratuit ou paiement d'une formule ensuite.
     */
    @Transactional
    public MySchoolDto register(Long userId, SchoolRequest request) {
        userService.forbidManagedAccount(userId, "Un compte élève ne peut pas inscrire d'école");
        if (schoolRepository.findByManagerUserId(userId).isPresent()) {
            throw new ConflictException("Vous gérez déjà une école");
        }
        School school = newSchool(request);
        school.setManagerUserId(userId);
        userService.grantRole(userId, RoleName.SCHOOL_ADMIN);
        return toMine(school);
    }

    @Transactional(readOnly = true)
    public MySchoolDto mine(Long userId) {
        return toMine(requireManaged(userId));
    }

    /** Coordonnées modifiables par le gestionnaire ; le statut reste réservé à l'administration. */
    @Transactional
    public MySchoolDto updateMine(Long userId, UpdateSchoolRequest request) {
        School school = requireManaged(userId);
        update(school.getId(), new UpdateSchoolRequest(request.name(), request.city(), request.country(),
                request.contactEmail(), request.phone(), null));
        return toMine(school);
    }

    /** Essai gratuit (formule d'essai), possible tant que l'école n'a eu aucune licence. */
    @Transactional
    public MySchoolDto startTrial(Long userId) {
        School school = requireActiveManaged(userId);
        if (licenseRepository.existsBySchoolId(school.getId())) {
            throw new ConflictException("L'essai gratuit n'est possible que pour une école sans licence");
        }
        LicensePlan plan = planService.listActiveEntities().stream().filter(LicensePlan::isTrial).findFirst()
                .orElseThrow(() -> new ConflictException("Aucun essai gratuit n'est proposé pour le moment"));
        Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        createLicense(school, plan, plan.getSeats(), plan.getDurationDays(), BigDecimal.ZERO, start,
                LicenseSource.TRIAL, null);
        return toMine(school);
    }

    /** Paiement en ligne d'une formule ; la licence est créée à la confirmation du paiement. */
    @Transactional
    public CheckoutResponse checkout(Long userId, String planCode) {
        School school = requireActiveManaged(userId);
        LicensePlan plan = planService.require(planCode.trim());
        if (!plan.isActive() || plan.isTrial() || plan.getPrice().signum() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cette formule ne peut pas être achetée en ligne");
        }
        // Pendant une licence (en cours ou à venir), seule une formule supérieure peut être achetée
        int held = heldSeats(school.getId(), Instant.now());
        if (held > 0 && plan.getSeats() <= held) {
            throw new ConflictException("Votre école a déjà une licence de " + held
                    + " places en cours : seule une formule supérieure peut être achetée");
        }
        return paymentService.startSchoolLicenseCheckout(userId, new SchoolLicenseCheckout(school.getId(),
                school.getName(), plan.getCode(), plan.getSeats(), plan.getDurationDays(), plan.getPrice()));
    }

    /**
     * Paiement d'une licence confirmé (même transaction que la confirmation) : crée la licence, à la suite de la
     * licence en cours. Une confirmation reçue deux fois ne crée qu'une licence.
     */
    @EventListener
    @Transactional
    public void onLicensePaid(SchoolLicensePaidEvent event) {
        if (licenseRepository.existsByPaymentId(event.paymentId())) {
            return;
        }
        School school = require(event.schoolId());
        LicensePlan plan = planService.find(event.planCode()).orElse(null);
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        // Une formule supérieure prend effet tout de suite ; sans licence en cours, la licence commence aussi maintenant
        createLicense(school, plan, event.seats(), event.days(), event.amount(), now, LicenseSource.PAYMENT,
                event.paymentId());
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

        SchoolLicense license = createLicense(school, plan, seats, days, price, start, LicenseSource.MANUAL, null);
        license.setNote(blankToNull(request.note()));
        return toDetail(school);
    }

    private SchoolLicense createLicense(School school, LicensePlan plan, int seats, int days, BigDecimal price,
            Instant start, LicenseSource source, Long paymentId) {
        SchoolLicense license = new SchoolLicense();
        license.setSchool(school);
        license.setPlan(plan);
        license.setSeats(seats);
        license.setStartsAt(start);
        license.setEndsAt(start.plus(Duration.ofDays(days)));
        license.setPrice(price);
        license.setSource(source);
        license.setPaymentId(paymentId);
        SchoolLicense saved = licenseRepository.save(license);
        if (school.getManagerUserId() != null) {
            events.publishEvent(new SchoolLicenseActivatedEvent(school.getId(), school.getManagerUserId()));
        }
        return saved;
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

    /** Places de la plus grande licence active non terminée (en cours ou à venir), essai compris ; 0 sinon. */
    private int heldSeats(Long schoolId, Instant now) {
        return licenseRepository.findBySchoolIdOrderByStartsAtDesc(schoolId).stream()
                .filter(license -> license.getStatus() == LicenseStatus.ACTIVE && license.getEndsAt().isAfter(now))
                .mapToInt(SchoolLicense::getSeats)
                .max()
                .orElse(0);
    }

    /** Places de la licence en cours (0 sans licence en cours). */
    int currentSeats(School school) {
        return currentLicense(school).map(SchoolLicense::getSeats).orElse(0);
    }

    /** Licence en cours : si plusieurs se chevauchent (montée de formule), celle qui a le plus de places, puis qui finit le plus tard. */
    java.util.Optional<SchoolLicense> currentLicense(School school) {
        Instant now = Instant.now();
        return licenseRepository.findBySchoolIdOrderByStartsAtDesc(school.getId()).stream()
                .filter(license -> license.isCurrent(now))
                .max(CURRENT_FIRST);
    }

    /** Nom de l'école gérée par ce compte, si elle a déjà eu au moins une licence (essai compris). */
    @Transactional(readOnly = true)
    public java.util.Optional<String> licensedSchoolName(Long userId) {
        return schoolRepository.findByManagerUserId(userId)
                .filter(school -> licenseRepository.existsBySchoolId(school.getId()))
                .map(School::getName);
    }

    School requireManaged(Long userId) {
        return schoolRepository.findByManagerUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Vous ne gérez aucune école"));
    }

    private School requireActiveManaged(Long userId) {
        School school = requireManaged(userId);
        if (school.getStatus() != SchoolStatus.ACTIVE) {
            throw new ConflictException("Votre école est suspendue : contactez l'administration");
        }
        return school;
    }

    private MySchoolDto toMine(School school) {
        return new MySchoolDto(toDetail(school), !licenseRepository.existsBySchoolId(school.getId()),
                studentRepository.countBySchoolIdAndActiveTrue(school.getId()));
    }

    private School require(Long id) {
        return schoolRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("École introuvable"));
    }

    private SchoolDetailDto toDetail(School school) {
        Instant now = Instant.now();
        List<SchoolLicense> licenses = licenseRepository.findBySchoolIdOrderByStartsAtDesc(school.getId());
        UserDto manager = school.getManagerUserId() == null ? null : userService.getById(school.getManagerUserId());
        return new SchoolDetailDto(school.getId(), school.getName(), school.getCode(), school.getCity(),
                school.getCountry(), school.getContactEmail(), school.getPhone(), school.getStatus(),
                manager == null ? null : manager.fullName(), manager == null ? null : manager.email(),
                currentOf(licenses, now), licenses.stream().map(license -> toDto(license, now)).toList(),
                school.getCreatedAt());
    }

    /** Licence en cours (celle qui finit le plus tard si plusieurs se chevauchent), {@code null} si aucune. */
    private static LicenseDto currentOf(List<SchoolLicense> licenses, Instant now) {
        return licenses.stream()
                .filter(license -> license.isCurrent(now))
                .max(CURRENT_FIRST)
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
