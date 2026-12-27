package com.educa.backend.testimonial;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.educa.backend.certificate.CertificateService;
import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.config.EducaProperties;
import com.educa.backend.course.CourseService;
import com.educa.backend.enrollment.EnrollmentService;
import com.educa.backend.notification.EmailService;
import com.educa.backend.notification.NotificationService;
import com.educa.backend.notification.NotificationType;
import com.educa.backend.school.SchoolService;
import com.educa.backend.storage.FileTypeDetector;
import com.educa.backend.storage.StorageService;
import com.educa.backend.testimonial.dto.AdminTestimonialDto;
import com.educa.backend.testimonial.dto.MyTestimonialDto;
import com.educa.backend.testimonial.dto.TestimonialAuthorDto;
import com.educa.backend.testimonial.dto.TestimonialDto;
import com.educa.backend.testimonial.dto.TestimonialRequest;
import com.educa.backend.testimonial.dto.TestimonialSummaryDto;
import com.educa.backend.testimonial.dto.UpdateTestimonialRequest;
import com.educa.backend.translation.TranslationService;
import com.educa.backend.user.UserService;
import com.educa.backend.user.dto.PublicAuthorDto;
import com.educa.backend.user.dto.UserDto;

/**
 * Témoignages : éligibilité (vérifiée ici, jamais par l'interface), dépôt, modération et affichage public.
 * Un témoignage modifié repasse en attente : rien n'est public sans avoir été relu. Les témoignages des comptes
 * désactivés ou supprimés ne sont plus affichés.
 */
@Service
public class TestimonialService {

    private static final Set<String> VIDEO_MIME_TYPES = Set.of("video/mp4", "video/webm");

    /** Environ une minute de vidéo, comme la vidéo de démo d'un cours. */
    private static final long MAX_VIDEO_BYTES = 50L * 1024 * 1024;

    private final TestimonialRepository repository;
    private final UserService userService;
    private final EnrollmentService enrollmentService;
    private final CertificateService certificateService;
    private final CourseService courseService;
    private final SchoolService schoolService;
    private final NotificationService notificationService;
    private final EmailService emailService;
    private final StorageService storageService;
    private final FileTypeDetector fileTypeDetector;
    private final String publicBaseUrl;

    private final TranslationService translations;

    public TestimonialService(TestimonialRepository repository, UserService userService,
            EnrollmentService enrollmentService, CertificateService certificateService, CourseService courseService,
            SchoolService schoolService, NotificationService notificationService, EmailService emailService,
            EducaProperties properties, StorageService storageService, FileTypeDetector fileTypeDetector,
            TranslationService translations) {
        this.translations = translations;
        this.storageService = storageService;
        this.fileTypeDetector = fileTypeDetector;
        this.repository = repository;
        this.userService = userService;
        this.enrollmentService = enrollmentService;
        this.certificateService = certificateService;
        this.courseService = courseService;
        this.schoolService = schoolService;
        this.notificationService = notificationService;
        this.emailService = emailService;
        this.publicBaseUrl = properties.publicBaseUrl();
    }

    // ---------- éligibilité ----------

    /**
     * Profils sous lesquels ce compte peut témoigner : apprenant (un cours terminé ou un certificat), formateur
     * (un cours publié), école (gestionnaire d'une école ayant eu une licence). Jamais pour un compte élève.
     */
    @Transactional(readOnly = true)
    public List<TestimonialAudience> allowedAudiences(Long userId) {
        if (userService.isManagedAccount(userId)) {
            return List.of();
        }
        List<TestimonialAudience> allowed = new ArrayList<>();
        boolean finishedCourse = enrollmentService.enrollmentsOf(List.of(userId)).stream()
                .anyMatch(e -> e.completed() || e.progressPercent() >= 100);
        if (finishedCourse || !certificateService.certifiedCourses(List.of(userId)).isEmpty()) {
            allowed.add(TestimonialAudience.LEARNER);
        }
        if (courseService.hasPublishedCourse(userId)) {
            allowed.add(TestimonialAudience.INSTRUCTOR);
        }
        if (schoolService.licensedSchoolName(userId).isPresent()) {
            allowed.add(TestimonialAudience.SCHOOL);
        }
        return allowed;
    }

    // ---------- mon témoignage ----------

    @Transactional(readOnly = true)
    public MyTestimonialDto mine(Long userId) {
        return new MyTestimonialDto(allowedAudiences(userId),
                repository.findByUserId(userId).map(TestimonialService::toMine).orElse(null));
    }

    /** Dépose ou modifie mon témoignage : il (re)passe en attente et les admins sont prévenus. */
    @Transactional
    public MyTestimonialDto save(Long userId, TestimonialRequest request) {
        userService.forbidManagedAccount(userId, "Un compte élève ne peut pas publier de témoignage");
        if (!allowedAudiences(userId).contains(request.audience())) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Vous ne pouvez pas encore témoigner sous ce profil : il faut avoir réellement utilisé Omnia");
        }
        Testimonial testimonial = repository.findByUserId(userId).orElseGet(Testimonial::new);
        testimonial.setUserId(userId);
        testimonial.setAudience(request.audience());
        testimonial.setBody(request.body().trim());
        testimonial.setStars(request.stars().shortValue());
        testimonial.setLanguage(request.language());
        testimonial.setConsentAt(Instant.now());
        testimonial.setStatus(TestimonialStatus.PENDING);
        testimonial.setRejectionReason(null);
        repository.save(testimonial);
        notifyAdmins(testimonial);
        return mine(userId);
    }

    /** Retire mon témoignage (suppression définitive, vidéo comprise). */
    @Transactional
    public void delete(Long userId) {
        remove(requireMine(userId));
    }

    // ---------- vidéo ----------

    /** Ajoute ou remplace la vidéo de mon témoignage : il repasse en attente (nouveau contenu à relire). */
    @Transactional
    public MyTestimonialDto uploadVideo(Long userId, MultipartFile file) {
        Testimonial testimonial = requireMine(userId);
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Fichier vide");
        }
        if (file.getSize() > MAX_VIDEO_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Vidéo trop volumineuse (max 50 Mo, environ une minute)");
        }
        String detected = fileTypeDetector.detect(file);
        if (!VIDEO_MIME_TYPES.contains(detected)) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Vidéo non autorisée (MP4 ou WEBM) : " + detected);
        }
        String previousKey = testimonial.getVideoKey();
        testimonial.setVideoKey(storageService.store(file, "testimonials/" + testimonial.getId()));
        testimonial.setVideoType(detected);
        testimonial.setStatus(TestimonialStatus.PENDING);
        testimonial.setRejectionReason(null);
        repository.saveAndFlush(testimonial);
        if (previousKey != null) {
            storageService.delete(previousKey);
        }
        notifyAdmins(testimonial);
        return mine(userId);
    }

    /** Retire la vidéo : le texte, déjà relu, garde son statut. */
    @Transactional
    public MyTestimonialDto removeVideo(Long userId) {
        Testimonial testimonial = requireMine(userId);
        if (testimonial.getVideoKey() != null) {
            storageService.delete(testimonial.getVideoKey());
            testimonial.setVideoKey(null);
            testimonial.setVideoType(null);
        }
        return mine(userId);
    }

    /** Vidéo d'un témoignage : publique s'il est publié (auteur actif) ; sinon réservée à son auteur et aux admins. */
    @Transactional(readOnly = true)
    public Video video(Long id, Long viewerId, boolean admin) {
        Testimonial t = require(id);
        boolean isPublic = t.getStatus() == TestimonialStatus.APPROVED
                && userService.activeAuthors(List.of(t.getUserId())).containsKey(t.getUserId());
        if (t.getVideoKey() == null || !(isPublic || admin || t.getUserId().equals(viewerId))) {
            throw new ResourceNotFoundException("Vidéo introuvable");
        }
        return new Video(storageService.loadAsResource(t.getVideoKey()), t.getVideoType());
    }

    public record Video(Resource resource, String mimeType) {
    }

    // ---------- affichage public ----------

    /**
     * Témoignages publiés. Avec {@code featured} : seulement ceux mis en avant, dans l'ordre choisi par l'admin.
     * Sinon : ceux rédigés dans la langue de l'interface d'abord, puis les mis en avant, puis les plus récents.
     */
    @Transactional(readOnly = true)
    public Page<TestimonialDto> published(TestimonialAudience audience, boolean featured, String lang,
            Pageable pageable) {
        List<Testimonial> approved = repository.findByStatus(TestimonialStatus.APPROVED).stream()
                .filter(t -> audience == null || t.getAudience() == audience)
                .filter(t -> !featured || t.isFeatured())
                .toList();
        Map<Long, PublicAuthorDto> authors = userService.activeAuthors(
                approved.stream().map(Testimonial::getUserId).toList());
        Comparator<Testimonial> order = featured
                ? Comparator.comparingInt(Testimonial::getPosition)
                : Comparator.<Testimonial, Boolean>comparing(t -> !t.getLanguage().equals(lang))
                        .thenComparing(t -> !t.isFeatured())
                        .thenComparingInt(Testimonial::getPosition);
        List<Testimonial> sorted = approved.stream()
                .filter(t -> authors.containsKey(t.getUserId()))
                .sorted(order.thenComparing(Testimonial::getReviewedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        int from = (int) Math.min(pageable.getOffset(), sorted.size());
        int to = Math.min(from + pageable.getPageSize(), sorted.size());
        List<Testimonial> shown = sorted.subList(from, to);
        // Texte traduit dans la langue de l'interface (traduction automatique), sinon l'original
        var found = translations.localize(lang, shown.stream().map(t -> new TranslationService.Item(TESTIMONIAL,
                t.getId(), t.getLanguage(), Map.of("body", t.getBody()))).toList());
        Map<Long, String> headlines = new java.util.HashMap<>();
        shown.forEach(t -> {
            PublicAuthorDto a = authors.get(t.getUserId());
            if (a.headline() != null) headlines.put(t.getUserId(), a.headline());
        });
        Map<Long, String> localizedHeadlines = userService.localizedHeadlines(headlines, lang);
        List<TestimonialDto> visible = shown.stream().map(t -> {
            PublicAuthorDto a = authors.get(t.getUserId());
            PublicAuthorDto shownAuthor = new PublicAuthorDto(a.fullName(),
                    localizedHeadlines.getOrDefault(t.getUserId(), a.headline()), a.country(), a.photoUrl());
            return new TestimonialDto(t.getId(), t.getAudience(),
                    TranslationService.pick(found, TESTIMONIAL, t.getId(), "body", t.getBody()), t.getStars(),
                    t.getLanguage(), t.getVideoKey() != null, author(t, shownAuthor), t.getReviewedAt());
        }).toList();
        return new PageImpl<>(visible, pageable, sorted.size());
    }

    private static final String TESTIMONIAL = "TESTIMONIAL";

    @Transactional(readOnly = true)
    public TestimonialSummaryDto summary() {
        List<TestimonialDto> all = published(null, false, null, PageRequest.of(0, Integer.MAX_VALUE)).getContent();
        return new TestimonialSummaryDto(
                all.isEmpty() ? null : Math.round(all.stream().mapToInt(TestimonialDto::stars).average().orElse(0)
                        * 10) / 10.0,
                all.size());
    }

    // ---------- modération ----------

    @Transactional(readOnly = true)
    public Page<AdminTestimonialDto> adminList(TestimonialStatus status, TestimonialAudience audience,
            Pageable pageable) {
        Page<Testimonial> page = repository.search(status, audience, pageable);
        Map<Long, PublicAuthorDto> authors = userService.activeAuthors(
                page.getContent().stream().map(Testimonial::getUserId).toList());
        return page.map(t -> toAdmin(t, authors.get(t.getUserId())));
    }

    @Transactional(readOnly = true)
    public long countPending() {
        return repository.countByStatus(TestimonialStatus.PENDING);
    }

    /** Publie le témoignage ; son auteur est prévenu (notification et email). */
    @Transactional
    public AdminTestimonialDto approve(Long id, Long adminId) {
        Testimonial t = require(id);
        t.setStatus(TestimonialStatus.APPROVED);
        t.setRejectionReason(null);
        t.setReviewedAt(Instant.now());
        t.setReviewedBy(adminId);
        notificationService.notify(t.getUserId(), NotificationType.TESTIMONIAL_APPROVED, null, null, "/testimonials");
        UserDto author = userService.getById(t.getUserId());
        if (author.emailNotifications()) {
            afterCommit(() -> emailService.send(author.email(), author.preferredLanguage(), "testimonialApproved",
                    author.fullName(), publicBaseUrl + "/testimonials"));
        }
        return toAdmin(t, userService.activeAuthors(List.of(t.getUserId())).get(t.getUserId()));
    }

    /** Refuse un témoignage en attente, ou retire un témoignage publié : le motif est envoyé à son auteur. */
    @Transactional
    public AdminTestimonialDto reject(Long id, Long adminId, String reason) {
        Testimonial t = require(id);
        String motive = reason.trim();
        t.setStatus(TestimonialStatus.REJECTED);
        t.setRejectionReason(motive);
        t.setFeatured(false);
        t.setReviewedAt(Instant.now());
        t.setReviewedBy(adminId);
        notificationService.notify(t.getUserId(), NotificationType.TESTIMONIAL_REJECTED, null, motive,
                "/account/testimonial");
        UserDto author = userService.getById(t.getUserId());
        if (author.emailNotifications()) {
            afterCommit(() -> emailService.send(author.email(), author.preferredLanguage(), "testimonialRejected",
                    author.fullName(), motive, publicBaseUrl + "/account/testimonial"));
        }
        return toAdmin(t, userService.activeAuthors(List.of(t.getUserId())).get(t.getUserId()));
    }

    /** Mise en avant et ordre ; seul un témoignage publié peut être mis en avant. */
    @Transactional
    public AdminTestimonialDto update(Long id, UpdateTestimonialRequest request) {
        Testimonial t = require(id);
        if (Boolean.TRUE.equals(request.featured()) && t.getStatus() != TestimonialStatus.APPROVED) {
            throw new ApiException(HttpStatus.CONFLICT, "Seul un témoignage publié peut être mis en avant");
        }
        if (request.featured() != null) {
            t.setFeatured(request.featured());
        }
        if (request.position() != null) {
            t.setPosition(request.position());
        }
        return toAdmin(t, userService.activeAuthors(List.of(t.getUserId())).get(t.getUserId()));
    }

    @Transactional
    public void adminDelete(Long id) {
        remove(require(id));
    }

    // ---------- outils ----------

    private Testimonial requireMine(Long userId) {
        return repository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Vous n'avez pas de témoignage"));
    }

    private void remove(Testimonial testimonial) {
        String videoKey = testimonial.getVideoKey();
        repository.delete(testimonial);
        if (videoKey != null) {
            storageService.delete(videoKey);
        }
    }

    private void notifyAdmins(Testimonial testimonial) {
        String author = userService.displayNameById(testimonial.getUserId());
        for (Long adminId : userService.activeAdminIds()) {
            notificationService.notify(adminId, NotificationType.TESTIMONIAL_SUBMITTED, author,
                    testimonial.getAudience().name(), "/admin/testimonials");
        }
    }

    private Testimonial require(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Témoignage introuvable"));
    }

    private TestimonialAuthorDto author(Testimonial t, PublicAuthorDto user) {
        if (user == null) {
            return new TestimonialAuthorDto("—", null, null, null, null);
        }
        Optional<String> school = t.getAudience() == TestimonialAudience.SCHOOL
                ? schoolService.licensedSchoolName(t.getUserId())
                : Optional.empty();
        return new TestimonialAuthorDto(user.fullName(), user.headline(), user.country(), user.photoUrl(),
                school.orElse(null));
    }

    private AdminTestimonialDto toAdmin(Testimonial t, PublicAuthorDto user) {
        return new AdminTestimonialDto(t.getId(), t.getUserId(), t.getAudience(), t.getBody(), t.getStars(),
                t.getLanguage(), t.getVideoKey() != null, author(t, user), t.getStatus(), t.getRejectionReason(),
                t.isFeatured(), t.getPosition(), t.getCreatedAt(), t.getUpdatedAt());
    }

    private static MyTestimonialDto.Mine toMine(Testimonial t) {
        return new MyTestimonialDto.Mine(t.getId(), t.getAudience(), t.getBody(), t.getStars(), t.getLanguage(),
                t.getVideoKey() != null, t.getStatus(), t.getRejectionReason(), t.getUpdatedAt());
    }

    /** L'email ne part qu'une fois la décision enregistrée (jamais pour une transaction annulée). */
    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
