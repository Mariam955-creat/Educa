package com.educa.backend.course;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.educa.backend.common.Slugs;
import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ConflictException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.course.dto.ChapterDto;
import com.educa.backend.course.dto.CourseDetailDto;
import com.educa.backend.course.dto.CourseRequest;
import com.educa.backend.course.dto.CourseSummaryDto;
import com.educa.backend.course.dto.TrashedCourseDto;
import com.educa.backend.language.LanguageService;
import com.educa.backend.security.CurrentUser;
import com.educa.backend.user.UserService;
import com.educa.backend.user.dto.PublicProfileDto;

@Service
public class CourseService {

    private final CourseRepository courseRepository;
    private final ContentRepository contentRepository;
    private final CourseTranslationRepository courseTranslationRepository;
    private final ChapterTranslationRepository chapterTranslationRepository;
    private final CourseMapper mapper;
    private final UserService userService;
    private final LanguageService languageService;
    private final List<CourseDeletionGuard> deletionGuards;
    private final CourseAudienceProvider audienceProvider;
    private final CourseRatingProvider ratingProvider;
    /** Validation obligatoire avant publication par un formateur (désactivable pour les tests hors modération). */
    private final boolean reviewRequired;

    private final org.springframework.context.ApplicationEventPublisher events;
    private final CourseLocalizer localizer;

    public CourseService(CourseRepository courseRepository, ContentRepository contentRepository,
                         CourseTranslationRepository courseTranslationRepository,
                         ChapterTranslationRepository chapterTranslationRepository,
                         CourseMapper mapper, UserService userService, LanguageService languageService,
                         List<CourseDeletionGuard> deletionGuards, CourseAudienceProvider audienceProvider,
                         CourseRatingProvider ratingProvider,
                         @org.springframework.beans.factory.annotation.Value("${educa.courses.review-required:true}") boolean reviewRequired,
                         org.springframework.context.ApplicationEventPublisher events, CourseLocalizer localizer) {
        this.localizer = localizer;
        this.events = events;
        this.courseRepository = courseRepository;
        this.contentRepository = contentRepository;
        this.courseTranslationRepository = courseTranslationRepository;
        this.chapterTranslationRepository = chapterTranslationRepository;
        this.mapper = mapper;
        this.userService = userService;
        this.languageService = languageService;
        this.deletionGuards = deletionGuards;
        this.audienceProvider = audienceProvider;
        this.ratingProvider = ratingProvider;
        this.reviewRequired = reviewRequired;
    }

    // ---------- écriture (formateur propriétaire / admin) ----------

    @Transactional
    public CourseSummaryDto create(Long instructorId, CourseRequest request) {
        Course course = new Course();
        course.setInstructorId(instructorId);
        applyRequest(course, request);
        course.setSlug(Slugs.unique(Slugs.slugify(request.title()), courseRepository::existsBySlug));
        return toSummary(courseRepository.save(course));
    }

    @Transactional
    public CourseSummaryDto update(Long courseId, CourseRequest request) {
        Course course = requireOwned(courseId);
        applyRequest(course, request);
        return toSummary(course);
    }

    @Transactional
    public void delete(Long courseId) {
        // Suppression douce : le cours part à la corbeille (restaurable) et est dépublié — il sort du
        // catalogue et ne peut plus être acheté ni suivi par de nouveaux apprenants.
        Course course = requireOwned(courseId);
        if (!course.isDeleted()) {
            course.setDeletedAt(Instant.now());
            course.setPublished(false);
        }
    }

    /** Sort un cours de la corbeille ; il reste en brouillon, à republier par son formateur. */
    @Transactional
    public CourseSummaryDto restore(Long courseId) {
        Course course = requireOwned(courseId);
        course.setDeletedAt(null);
        return toSummary(course);
    }

    /**
     * Suppression définitive, depuis la corbeille uniquement. Refusée si le cours a des inscrits : les clés
     * étrangères en cascade effaceraient leurs progressions, certificats et paiements.
     */
    @Transactional
    public void deletePermanently(Long courseId) {
        Course course = requireOwned(courseId);
        if (!course.isDeleted()) {
            throw new ConflictException("Mettez d'abord le cours à la corbeille.");
        }
        if (deletionGuards.stream().anyMatch(guard -> guard.blocksDeletion(courseId))) {
            throw new ConflictException("Ce cours a des apprenants inscrits : il ne peut pas être supprimé définitivement.");
        }
        courseRepository.delete(course);
    }

    /** Corbeille d'un formateur, ou de toute la plateforme si {@code instructorId} est {@code null} (admin). */
    @Transactional(readOnly = true)
    public List<TrashedCourseDto> trash(Long instructorId) {
        List<Course> courses = courseRepository.findTrash(instructorId);
        CourseStats stats = statsFor(courses);
        return courses.stream()
                .map(c -> new TrashedCourseDto(c.getId(), c.getTitle(), userService.displayNameById(c.getInstructorId()),
                        coverImageUrl(c), stats.learners(c.getId()), c.getDeletedAt()))
                .toList();
    }

    /** Le formateur a-t-il au moins un cours publié (et pas à la corbeille) ? */
    @Transactional(readOnly = true)
    public boolean hasPublishedCourse(Long instructorId) {
        return courseRepository.existsByInstructorIdAndPublishedTrueAndDeletedAtIsNull(instructorId);
    }

    /**
     * Publie ou retire un cours. Un formateur ne peut publier qu'un cours validé par l'administration (sinon
     * {@code 409} : il doit le soumettre) ; un admin publie directement, ce qui vaut validation. Le retrait est libre.
     */
    @Transactional
    public CourseSummaryDto setPublished(Long courseId, boolean published) {
        Course course = requireOwned(courseId);
        if (published && reviewRequired && !CurrentUser.isAdmin()
                && course.getReviewStatus() != CourseReviewStatus.APPROVED) {
            throw new ConflictException(
                    "Ce cours doit d'abord être validé par l'administration : soumettez-le pour validation");
        }
        boolean newlyPublished = published && !course.isPublished();
        course.setPublished(published);
        if (newlyPublished) {
            events.publishEvent(new CoursePublishedEvent(course.getId(), course.getInstructorId()));
        }
        if (published && course.getReviewStatus() != CourseReviewStatus.APPROVED) {
            course.setReviewStatus(CourseReviewStatus.APPROVED);
            course.setReviewReason(null);
            course.setReviewedAt(Instant.now());
        }
        return toSummary(course);
    }

    // ---------- lecture ----------

    /**
     * Catalogue public filtré, trié et paginé. Les critères simples sont filtrés en base ; le prix payé (promotion
     * comprise), la note et les tris par popularité ou par note dépendent de données calculées ou tenues par
     * d'autres modules, et sont donc appliqués en mémoire sur les cours retenus. Adapté à un catalogue de
     * quelques centaines de cours ; au-delà, il faudrait dénormaliser ces valeurs dans {@code courses}.
     */
    @Transactional(readOnly = true)
    public Page<CourseSummaryDto> catalog(CatalogQuery query, String displayLanguage, Pageable pageable) {
        Instant now = Instant.now();
        List<Course> matching = courseRepository.findPublished(
                        StringUtils.hasText(query.q()) ? query.q().trim() : null,
                        StringUtils.hasText(query.language()) ? query.language() : null,
                        query.category(), query.level()).stream()
                .filter(course -> query.maxPrice() == null
                        || course.effectivePrice(now).compareTo(query.maxPrice()) <= 0)
                .filter(course -> query.instructorId() == null || query.instructorId().equals(course.getInstructorId()))
                .filter(course -> query.ids() == null || query.ids().contains(course.getId()))
                .filter(course -> !query.promoOnly() || course.isPromoActive(now))
                .toList();
        CourseStats stats = statsFor(matching);
        List<Course> sorted = matching.stream()
                .filter(course -> query.minRating() == null || hasRatingAtLeast(stats.rating(course.getId()),
                        query.minRating()))
                .sorted(catalogOrder(query.sort(), stats, now))
                .toList();

        int from = (int) Math.min(pageable.getOffset(), sorted.size());
        int to = Math.min(from + pageable.getPageSize(), sorted.size());
        List<Course> pageContent = sorted.subList(from, to);
        Map<Long, CourseTranslation> translations = courseTranslationsFor(pageContent, displayLanguage);
        CourseLocalizer.Localized machine = localizer.cards(pageContent, displayLanguage);
        List<CourseSummaryDto> summaries = pageContent.stream()
                .map(course -> toSummary(course, translations.get(course.getId()), stats, machine))
                .toList();
        return new PageImpl<>(summaries, pageable, sorted.size());
    }

    private static boolean hasRatingAtLeast(CourseRatingProvider.RatingStats rating, double minimum) {
        return rating != null && rating.count() > 0 && rating.average() >= minimum;
    }

    /** Ordre du catalogue ; à égalité, les plus récents d'abord, puis l'id pour un ordre stable entre les pages. */
    private static Comparator<Course> catalogOrder(CatalogQuery.CatalogSort sort, CourseStats stats, Instant now) {
        Comparator<Course> newest = Comparator.comparing(Course::getCreatedAt,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Course::getId, Comparator.reverseOrder());
        if (sort == null) {
            return newest;
        }
        Comparator<Course> primary = switch (sort) {
            case NEWEST -> null;
            case POPULAR -> Comparator.comparingLong((Course c) -> stats.learners(c.getId())).reversed();
            case RATING -> Comparator
                    .comparingDouble((Course c) -> averageOrZero(stats.rating(c.getId()))).reversed()
                    .thenComparing(Comparator.comparingLong((Course c) -> ratingCount(stats.rating(c.getId())))
                            .reversed());
            case PRICE_ASC -> Comparator.comparing((Course c) -> c.effectivePrice(now));
            case PRICE_DESC -> Comparator.comparing((Course c) -> c.effectivePrice(now)).reversed();
        };
        return primary == null ? newest : primary.thenComparing(newest);
    }

    private static double averageOrZero(CourseRatingProvider.RatingStats rating) {
        return rating == null ? 0 : rating.average();
    }

    private static long ratingCount(CourseRatingProvider.RatingStats rating) {
        return rating == null ? 0 : rating.count();
    }

    /** Cours proposés aux élèves d'un niveau scolaire (licences école), les plus récents d'abord. */
    @Transactional(readOnly = true)
    public List<CourseSummaryDto> schoolCatalog(Long gradeLevelId, String displayLanguage) {
        List<Course> courses = courseRepository.findPublished(null, null, null, null).stream()
                .filter(course -> course.isOpenToSchoolLevel(gradeLevelId))
                .sorted(catalogOrder(null, null, Instant.now()))
                .toList();
        CourseStats stats = statsFor(courses);
        Map<Long, CourseTranslation> translations = courseTranslationsFor(courses, displayLanguage);
        CourseLocalizer.Localized machine = localizer.cards(courses, displayLanguage);
        return courses.stream().map(course -> toSummary(course, translations.get(course.getId()), stats, machine))
                .toList();
    }

    /** Le cours est proposé aux élèves de ce niveau (voir {@link Course#isOpenToSchoolLevel}). */
    @Transactional(readOnly = true)
    public boolean isOpenToSchoolLevel(Long courseId, Long gradeLevelId) {
        return courseRepository.findById(courseId).map(course -> course.isOpenToSchoolLevel(gradeLevelId)).orElse(false);
    }

    @Transactional(readOnly = true)
    public java.util.List<CourseSummaryDto> listByInstructor(Long instructorId) {
        List<Course> courses = courseRepository.findByInstructorIdAndDeletedAtIsNullOrderByCreatedAtDesc(instructorId);
        CourseStats stats = statsFor(courses);
        return courses.stream().map(course -> toSummary(course, null, stats)).toList();
    }

    /** Tous les cours, publiés ou non (administration). */
    @Transactional(readOnly = true)
    public Page<CourseSummaryDto> adminList(String q, Boolean published, Pageable pageable) {
        Page<Course> page = courseRepository.searchAll(StringUtils.hasText(q) ? q.trim() : null, published, pageable);
        CourseStats stats = statsFor(page.getContent());
        return page.map(course -> toSummary(course, null, stats));
    }

    /** Nombre total de cours et de cours publiés (tableau de bord admin). */
    @Transactional(readOnly = true)
    public long[] courseCounts() {
        return new long[] { courseRepository.countByDeletedAtIsNull(), courseRepository.countByPublishedTrue() };
    }

    /** Ids des cours d'un formateur (publiés ou non) — pour ses ventes et ses avis reçus. */
    @Transactional(readOnly = true)
    public List<Long> courseIdsByInstructor(Long instructorId) {
        return courseRepository.findByInstructorIdOrderByCreatedAtDesc(instructorId).stream().map(Course::getId).toList();
    }

    /** Id d'un cours visible (publié, ou propriétaire/ADMIN) — 404 sinon. */
    @Transactional(readOnly = true)
    public Long publicIdBySlug(String slug) {
        Course course = courseRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable"));
        if (course.isDeleted() || (!course.isPublished() && !isOwnerOrAdmin(course))) {
            throw new ResourceNotFoundException("Cours introuvable");
        }
        return course.getId();
    }

    @Transactional(readOnly = true)
    public CourseDetailDto getDetailBySlug(String slug, boolean contentsVisible, String displayLanguage) {
        Course course = courseRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable"));
        boolean privileged = isOwnerOrAdmin(course);
        // Un cours à la corbeille n'est plus consultable (ni éditable) avant restauration
        if (course.isDeleted() || (!course.isPublished() && !privileged)) {
            throw new ResourceNotFoundException("Cours introuvable");
        }
        boolean showContents = contentsVisible || privileged;

        CourseTranslation translation = StringUtils.hasText(displayLanguage)
                ? courseTranslationRepository.findByCourseIdAndLanguageCode(course.getId(), displayLanguage).orElse(null)
                : null;
        Map<Long, String> chapterTitles = chapterTranslationTitlesFor(course.getChapters(), displayLanguage);
        CourseLocalizer.Localized machine = localizer.detail(course, displayLanguage, showContents);

        List<ChapterDto> chapters = course.getChapters().stream()
                .map(ch -> {
                    String title = chapterTitles.containsKey(ch.getId()) ? chapterTitles.get(ch.getId())
                            : machine.get(CourseLocalizer.CHAPTER, ch.getId(), "title", ch.getTitle());
                    return showContents
                            ? new ChapterDto(ch.getId(), title, ch.getPosition(),
                                    mapper.toContentDtos(ch.getContents()).stream().map(machine::content).toList())
                            : new ChapterDto(ch.getId(), title, ch.getPosition(), List.of());
                })
                .toList();

        Long id = course.getId();
        String title = translation != null ? translation.getTitle()
                : machine.get(CourseLocalizer.COURSE, id, "title", course.getTitle());
        String description = translation != null && translation.getDescription() != null ? translation.getDescription()
                : machine.get(CourseLocalizer.COURSE, id, "description", course.getDescription());
        CourseStats stats = statsFor(List.of(course));
        CourseRatingProvider.RatingStats rating = stats.rating(course.getId());
        PublicProfileDto instructor = userService.publicProfile(course.getInstructorId(),
                course.isPublished() ? displayLanguage : null);

        return new CourseDetailDto(course.getId(), course.getSlug(), title, description,
                course.getLanguage(), course.isPublished(), course.getInstructorId(), instructor.fullName(),
                course.getControlWeight(), course.getExamWeight(), course.getPassThreshold(), showContents, chapters,
                course.getPrice(), coverImageUrl(course), stats.learners(course.getId()),
                rating != null ? rating.average() : null, rating != null ? rating.count() : 0,
                machine.get(CourseLocalizer.COURSE, id, "subtitle", course.getSubtitle()), course.getCategory(),
                course.getLevel(), course.getDurationHours(),
                splitLines(machine.get(CourseLocalizer.COURSE, id, "objectives", course.getObjectives())),
                splitLines(machine.get(CourseLocalizer.COURSE, id, "prerequisites", course.getPrerequisites())),
                machine.get(CourseLocalizer.COURSE, id, "targetAudience", course.getTargetAudience()),
                instructor.headline(), instructor.bio(), instructor.photoUrl(),
                course.getPromoPrice(), course.getPromoEndsAt(), course.isPromoActive(Instant.now()), previewVideoUrl(course),
                course.getReviewStatus(), isOwnerOrAdmin(course) ? course.getReviewReason() : null, course.getSubmittedAt());
    }

    /**
     * Fait traduire d'avance tous les cours publiés (fiche, chapitres, leçons) dans les langues de l'interface ;
     * seuls les textes pas encore traduits, ou modifiés depuis, partent chez DeepL. Renvoie le nombre de cours.
     */
    @Transactional(readOnly = true)
    public int prefillTranslations() {
        List<Course> published = courseRepository.findPublished(null, null, null, null);
        published.forEach(localizer::prefill);
        return published.size();
    }

    // ---------- helpers inter-modules ----------

    /** Charge un cours existant sans contrôle de droits (usage interne / lecture publiée). */
    @Transactional(readOnly = true)
    public Course requireCourse(Long courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Cours introuvable"));
    }

    /** Charge un cours et vérifie que l'utilisateur courant en est propriétaire (ou ADMIN). */
    @Transactional(readOnly = true)
    public Course requireOwned(Long courseId) {
        Course course = requireCourse(courseId);
        if (!isOwnerOrAdmin(course)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Ce cours ne vous appartient pas");
        }
        return course;
    }

    @Transactional(readOnly = true)
    public CourseSummaryDto summary(Long courseId) {
        return toSummary(requireCourse(courseId));
    }

    @Transactional(readOnly = true)
    public long contentCount(Long courseId) {
        return contentRepository.countByChapter_Course_Id(courseId);
    }

    /** Vrai si l'utilisateur courant est propriétaire du cours ou ADMIN (sans lever d'exception). */
    @Transactional(readOnly = true)
    public boolean isOwnerOrAdmin(Long courseId) {
        return courseRepository.findById(courseId).map(this::isOwnerOrAdmin).orElse(false);
    }

    /** Contexte textuel borné d'un cours (titre + description + chapitres + contenus TEXT), pour le chatbot. */
    @Transactional(readOnly = true)
    public String aiContext(Long courseId, int maxChars) {
        return aiContext(courseId, null, maxChars);
    }

    /**
     * Comme {@link #aiContext(Long, int)}, limité à un chapitre si {@code chapterId} est renseigné (génération des
     * questions d'un contrôle de chapitre). La langue du cours est indiquée en tête.
     */
    @Transactional(readOnly = true)
    public String aiContext(Long courseId, Long chapterId, int maxChars) {
        Course course = requireCourse(courseId);
        StringBuilder sb = new StringBuilder();
        sb.append("Titre : ").append(course.getTitle()).append('\n');
        if (course.getLanguage() != null) {
            sb.append("Langue du cours : ").append(course.getLanguage()).append('\n');
        }
        if (course.getDescription() != null && !course.getDescription().isBlank()) {
            sb.append("Description : ").append(course.getDescription()).append('\n');
        }
        for (Chapter chapter : course.getChapters()) {
            if (chapterId != null && !chapterId.equals(chapter.getId())) {
                continue;
            }
            sb.append("\n## ").append(chapter.getPosition()).append(". ").append(chapter.getTitle()).append('\n');
            for (Content content : chapter.getContents()) {
                sb.append("- ").append(content.getTitle());
                if (content.getTextBody() != null) {
                    sb.append(" : ").append(content.getTextBody());
                }
                if (content.getExerciseBody() != null) {
                    sb.append("\n  Exercice : ").append(content.getExerciseBody());
                }
                sb.append('\n');
                if (sb.length() >= maxChars) {
                    return sb.substring(0, maxChars) + "…";
                }
            }
        }
        return sb.toString();
    }

    // ---------- privé ----------

    private boolean isOwnerOrAdmin(Course course) {
        Long userId = CurrentUser.optionalId();
        return CurrentUser.isAdmin() || (userId != null && course.getInstructorId().equals(userId));
    }

    private void applyRequest(Course course, CourseRequest request) {
        course.setTitle(request.title().trim());
        course.setDescription(request.description());
        if (request.language() != null) {
            // Une langue désactivée après coup ne doit pas bloquer l'édition d'un cours existant
            // qui la garde inchangée — seule une sélection nouvelle/différente est validée.
            boolean changingLanguage = course.getId() == null || !request.language().equals(course.getLanguage());
            if (changingLanguage && !languageService.isActive(request.language())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Langue indisponible : " + request.language());
            }
            course.setLanguage(request.language());
        }
        if (request.controlWeight() != null) course.setControlWeight(request.controlWeight());
        if (request.examWeight() != null) course.setExamWeight(request.examWeight());
        if (request.passThreshold() != null) course.setPassThreshold(request.passThreshold());
        course.setPrice(request.price() != null ? request.price() : BigDecimal.ZERO);
        if (request.promoPrice() != null && request.promoPrice().compareTo(course.getPrice()) >= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Le prix promotionnel doit être inférieur au prix normal");
        }
        course.setPromoPrice(request.promoPrice());
        course.setPromoEndsAt(request.promoPrice() != null ? request.promoEndsAt() : null);
        // Présentation : remplacée en bloc (PUT), un champ absent est vidé
        course.setSubtitle(StringUtils.hasText(request.subtitle()) ? request.subtitle().trim() : null);
        course.setCategory(request.category());
        course.setLevel(request.level());
        course.setDurationHours(request.durationHours());
        course.setObjectives(joinLines(request.objectives()));
        course.setPrerequisites(joinLines(request.prerequisites()));
        course.setTargetAudience(StringUtils.hasText(request.targetAudience()) ? request.targetAudience().trim() : null);
        if (course.getControlWeight() + course.getExamWeight() != 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "control_weight + exam_weight doit valoir 100");
        }
    }

    private CourseSummaryDto toSummary(Course course) {
        return toSummary(course, null, statsFor(List.of(course)));
    }

    private CourseSummaryDto toSummary(Course course, CourseTranslation translation, CourseStats stats) {
        return toSummary(course, translation, stats, CourseLocalizer.Localized.NONE);
    }

    /**
     * Fiche d'un cours. Textes : traduction du formateur ({@code translation}), sinon traduction automatique
     * ({@code machine}), sinon l'original.
     */
    private CourseSummaryDto toSummary(Course course, CourseTranslation translation, CourseStats stats,
            CourseLocalizer.Localized machine) {
        Long id = course.getId();
        String title = translation != null ? translation.getTitle()
                : machine.get(CourseLocalizer.COURSE, id, "title", course.getTitle());
        String description = translation != null && translation.getDescription() != null ? translation.getDescription()
                : machine.get(CourseLocalizer.COURSE, id, "description", course.getDescription());
        String subtitle = machine.get(CourseLocalizer.COURSE, id, "subtitle", course.getSubtitle());
        CourseRatingProvider.RatingStats rating = stats.rating(course.getId());
        return new CourseSummaryDto(course.getId(), course.getSlug(), title, description,
                course.getLanguage(), course.isPublished(),
                userService.displayNameById(course.getInstructorId()), course.getChapters().size(),
                course.getPrice(), coverImageUrl(course), stats.learners(course.getId()),
                rating != null ? rating.average() : null, rating != null ? rating.count() : 0,
                subtitle, course.getCategory(), course.getLevel(), course.getDurationHours(),
                course.getPromoPrice(), course.getPromoEndsAt(), course.isPromoActive(Instant.now()), previewVideoUrl(course),
                course.getReviewStatus(), isOwnerOrAdmin(course) ? course.getReviewReason() : null, course.getSubmittedAt());
    }

    /**
     * URL publique de la couverture, ou {@code null}. Le paramètre {@code v} change à chaque nouvelle image
     * (la clé de stockage est unique) : le navigateur peut la garder en cache sans jamais servir l'ancienne.
     */
    static String previewVideoUrl(Course course) {
        if (course.getPreviewVideoKey() == null) {
            return null;
        }
        return "/api/v1/courses/" + course.getId() + "/preview?v="
                + Integer.toHexString(course.getPreviewVideoKey().hashCode());
    }

    static String coverImageUrl(Course course) {
        if (course.getCoverImageKey() == null) {
            return null;
        }
        return "/api/v1/courses/" + course.getId() + "/cover?v="
                + Integer.toHexString(course.getCoverImageKey().hashCode());
    }

    /** Inscrits et notes d'un lot de cours, chargés en deux requêtes groupées (pas de N+1 sur le catalogue). */
    private CourseStats statsFor(List<Course> courses) {
        if (courses.isEmpty()) {
            return new CourseStats(Map.of(), Map.of());
        }
        List<Long> ids = courses.stream().map(Course::getId).toList();
        return new CourseStats(audienceProvider.learnerCounts(ids), ratingProvider.ratingStats(ids));
    }

    private record CourseStats(Map<Long, Long> learnerCounts, Map<Long, CourseRatingProvider.RatingStats> ratings) {

        long learners(Long courseId) {
            return learnerCounts.getOrDefault(courseId, 0L);
        }

        CourseRatingProvider.RatingStats rating(Long courseId) {
            return ratings.get(courseId);
        }
    }

    /** Liste stockée une entrée par ligne (objectifs, prérequis) ; {@code null} si vide. */
    private static String joinLines(List<String> items) {
        if (items == null) {
            return null;
        }
        String joined = items.stream()
                .filter(StringUtils::hasText)
                .map(item -> item.trim().replace('\n', ' '))
                .collect(Collectors.joining("\n"));
        return joined.isEmpty() ? null : joined;
    }

    private static List<String> splitLines(String text) {
        return text == null ? List.of() : List.of(text.split("\n"));
    }

    /** Traductions (dans {@code displayLanguage}, si fourni) des cours d'une page, indexées par id de cours. */
    private Map<Long, CourseTranslation> courseTranslationsFor(List<Course> courses, String displayLanguage) {
        if (!StringUtils.hasText(displayLanguage) || courses.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = courses.stream().map(Course::getId).toList();
        return courseTranslationRepository.findByCourseIdInAndLanguageCode(ids, displayLanguage).stream()
                .collect(Collectors.toMap(CourseTranslation::getCourseId, t -> t));
    }

    /** Titres de chapitres traduits (dans {@code displayLanguage}, si fourni), indexés par id de chapitre. */
    private Map<Long, String> chapterTranslationTitlesFor(List<Chapter> chapters, String displayLanguage) {
        if (!StringUtils.hasText(displayLanguage) || chapters.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = chapters.stream().map(Chapter::getId).toList();
        return chapterTranslationRepository.findByChapterIdInAndLanguageCode(ids, displayLanguage).stream()
                .collect(Collectors.toMap(ChapterTranslation::getChapterId, ChapterTranslation::getTitle));
    }
}
