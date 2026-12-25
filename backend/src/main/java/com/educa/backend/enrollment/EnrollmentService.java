package com.educa.backend.enrollment;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.course.Course;
import com.educa.backend.course.ContentService;
import com.educa.backend.course.CourseService;
import com.educa.backend.course.dto.CourseSummaryDto;
import com.educa.backend.enrollment.dto.CourseProgressDto;
import com.educa.backend.enrollment.dto.EnrollmentDto;
import com.educa.backend.payment.PaymentService;

@Service
public class EnrollmentService {

    private final EnrollmentRepository enrollmentRepository;
    private final ProgressRepository progressRepository;
    private final CourseService courseService;
    private final ContentService contentService;
    private final PaymentService paymentService;
    private final SchoolLicenseAccess schoolAccess;

    public EnrollmentService(EnrollmentRepository enrollmentRepository, ProgressRepository progressRepository,
                             CourseService courseService, ContentService contentService,
                             PaymentService paymentService, SchoolLicenseAccess schoolAccess) {
        this.schoolAccess = schoolAccess;
        this.enrollmentRepository = enrollmentRepository;
        this.progressRepository = progressRepository;
        this.courseService = courseService;
        this.contentService = contentService;
        this.paymentService = paymentService;
    }

    @Transactional
    public EnrollmentDto enroll(Long userId, Long courseId) {
        Course course = courseService.requireCourse(courseId);
        if (!course.isPublished()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Ce cours n'est pas publié");
        }
        java.util.Optional<SchoolLicenseAccess.Decision> school = schoolAccess.decide(userId, courseId);
        if (school.isPresent()) {
            return enrollViaSchool(userId, courseId, school.get());
        }
        boolean paid = course.getPrice().signum() > 0;
        boolean purchased = !paid || paymentService.hasSucceededPayment(userId, courseId);
        boolean subscribed = !purchased && paymentService.hasActiveSubscription(userId);
        Enrollment existing = enrollmentRepository.findByUserIdAndCourseId(userId, courseId).orElse(null);
        if (existing != null) {
            // Une inscription par abonnement expiré se réactive par un achat ou un nouvel abonnement
            if (hasAccess(existing) || !(purchased || subscribed)) {
                throw new ApiException(HttpStatus.CONFLICT, "Vous êtes déjà inscrit à ce cours");
            }
            existing.setViaSubscription(!purchased);
            return toDto(enrollmentRepository.save(existing));
        }
        if (!purchased && !subscribed) {
            throw new ApiException(HttpStatus.PAYMENT_REQUIRED,
                    "Le paiement de ce cours ou un abonnement est requis pour s'inscrire");
        }
        Enrollment enrollment = new Enrollment();
        enrollment.setUserId(userId);
        enrollment.setCourseId(courseId);
        enrollment.setViaSubscription(!purchased);
        enrollmentRepository.save(enrollment);
        return toDto(enrollment);
    }

    /** Élève d'école : seuls les cours de sa licence, gratuitement ; aucun achat possible sur ce compte. */
    private EnrollmentDto enrollViaSchool(Long userId, Long courseId, SchoolLicenseAccess.Decision decision) {
        switch (decision) {
            case NOT_INCLUDED -> throw new ApiException(HttpStatus.FORBIDDEN,
                    "Ce cours n'est pas inclus dans la licence de ton école");
            case LICENSE_INACTIVE -> throw new ApiException(HttpStatus.PAYMENT_REQUIRED,
                    "La licence de ton école n'est plus active : rapproche-toi de ton école");
            case INCLUDED -> {
                // Inscription traitée plus bas
            }
        }
        Enrollment enrollment = enrollmentRepository.findByUserIdAndCourseId(userId, courseId).orElse(null);
        if (enrollment != null && enrollment.getStatus() != EnrollmentStatus.CANCELLED && hasAccess(enrollment)) {
            throw new ApiException(HttpStatus.CONFLICT, "Vous êtes déjà inscrit à ce cours");
        }
        if (enrollment == null) {
            enrollment = new Enrollment();
            enrollment.setUserId(userId);
            enrollment.setCourseId(courseId);
        }
        enrollment.setViaSchool(true);
        enrollment.setViaSubscription(false);
        return toDto(enrollmentRepository.save(enrollment));
    }

    @Transactional(readOnly = true)
    public List<EnrollmentDto> myEnrollments(Long userId) {
        return enrollmentRepository.findByUserIdOrderByEnrolledAtDesc(userId).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public CourseProgressDto completeContent(Long userId, Long contentId) {
        Long courseId = contentService.courseIdOf(contentId);
        Enrollment enrollment = requireActiveEnrollment(userId, courseId);
        if (!progressRepository.existsByEnrollmentIdAndContentId(enrollment.getId(), contentId)) {
            Progress progress = new Progress();
            progress.setEnrollmentId(enrollment.getId());
            progress.setContentId(contentId);
            progressRepository.save(progress);
        }
        return progressOf(enrollment, courseId);
    }

    @Transactional(readOnly = true)
    public CourseProgressDto courseProgress(Long userId, Long courseId) {
        Enrollment enrollment = requireActiveEnrollment(userId, courseId);
        return progressOf(enrollment, courseId);
    }

    @Transactional(readOnly = true)
    public boolean isEnrolled(Long userId, Long courseId) {
        return enrollmentRepository.findByUserIdAndCourseId(userId, courseId)
                .filter(e -> e.getStatus() != EnrollmentStatus.CANCELLED)
                .filter(this::hasAccess)
                .isPresent();
    }

    /**
     * Comme {@link #isEnrolled} mais lève {@code 403} au lieu de renvoyer un booléen si jamais inscrit
     * (ou inscription annulée). À utiliser par les points d'accès qui n'ont pas besoin de l'entité
     * {@link Enrollment} elle-même (celle-ci ne sort jamais du module).
     */
    @Transactional(readOnly = true)
    public void requireCourseAccess(Long userId, Long courseId) {
        requireActiveEnrollment(userId, courseId);
    }

    @Transactional(readOnly = true)
    public boolean contentsFullyCompleted(Long userId, Long courseId) {
        long total = courseService.contentCount(courseId);
        if (total == 0) {
            return false;
        }
        return enrollmentRepository.findByUserIdAndCourseId(userId, courseId)
                .map(e -> progressRepository.countByEnrollmentId(e.getId()) >= total)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public int progressPercent(Long userId, Long courseId) {
        long total = courseService.contentCount(courseId);
        return enrollmentRepository.findByUserIdAndCourseId(userId, courseId)
                .map(e -> percent(progressRepository.countByEnrollmentId(e.getId()), total))
                .orElse(0);
    }

    @Transactional(readOnly = true)
    public List<Long> enrolledUserIds(Long courseId) {
        return enrollmentRepository.findByCourseId(courseId).stream().map(Enrollment::getUserId).toList();
    }

    /** Inscriptions totales et récentes (tableau de bord admin). */
    @Transactional(readOnly = true)
    public long[] enrollmentCounts(java.time.Instant recentSince) {
        return new long[] { enrollmentRepository.count(), enrollmentRepository.countByEnrolledAtAfter(recentSince) };
    }

    /** Inscriptions (non annulées) de ces utilisateurs, avec leur progression — en quelques requêtes. */
    @Transactional(readOnly = true)
    public List<com.educa.backend.enrollment.dto.UserEnrollmentDto> enrollmentsOf(java.util.Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        List<Enrollment> enrollments = enrollmentRepository.findByUserIdIn(userIds).stream()
                .filter(e -> e.getStatus() != EnrollmentStatus.CANCELLED)
                .toList();
        if (enrollments.isEmpty()) {
            return List.of();
        }
        java.util.Map<Long, Long> done = new java.util.HashMap<>();
        for (Object[] row : progressRepository.countByEnrollmentIds(enrollments.stream().map(Enrollment::getId).toList())) {
            done.put((Long) row[0], (Long) row[1]);
        }
        java.util.Map<Long, Long> totals = new java.util.HashMap<>();
        return enrollments.stream()
                .map(e -> new com.educa.backend.enrollment.dto.UserEnrollmentDto(e.getUserId(), e.getCourseId(),
                        percent(done.getOrDefault(e.getId(), 0L),
                                totals.computeIfAbsent(e.getCourseId(), courseService::contentCount)),
                        e.getStatus() == EnrollmentStatus.COMPLETED, e.isViaSchool(), e.getEnrolledAt()))
                .toList();
    }

    @Transactional
    public void markCompleted(Long userId, Long courseId) {
        enrollmentRepository.findByUserIdAndCourseId(userId, courseId).ifPresent(e -> {
            if (e.getStatus() != EnrollmentStatus.COMPLETED) {
                e.setStatus(EnrollmentStatus.COMPLETED);
                e.setCompletedAt(Instant.now());
                enrollmentRepository.save(e);
            }
        });
    }

    // ---------- privé ----------

    private Enrollment requireActiveEnrollment(Long userId, Long courseId) {
        Enrollment enrollment = enrollmentRepository.findByUserIdAndCourseId(userId, courseId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Vous n'êtes pas inscrit à ce cours"));
        if (enrollment.getStatus() == EnrollmentStatus.CANCELLED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Inscription annulée");
        }
        if (!hasAccess(enrollment)) {
            throw new ApiException(HttpStatus.PAYMENT_REQUIRED, enrollment.isViaSchool()
                    ? "La licence de ton école n'est plus active : rapproche-toi de ton école"
                    : "Votre abonnement est terminé : renouvelez-le ou achetez ce cours pour y accéder");
        }
        return enrollment;
    }

    /**
     * Une inscription par abonnement ne donne accès au contenu que tant que l'abonnement court (ou si le cours a
     * été acheté depuis) ; la progression et les certificats déjà obtenus restent acquis.
     */
    private boolean hasAccess(Enrollment enrollment) {
        if (enrollment.isViaSchool()) {
            return schoolAccess.decide(enrollment.getUserId(), enrollment.getCourseId())
                    .map(decision -> decision == SchoolLicenseAccess.Decision.INCLUDED)
                    .orElse(false);
        }
        if (!enrollment.isViaSubscription()) {
            return true;
        }
        return paymentService.hasActiveSubscription(enrollment.getUserId())
                || paymentService.hasSucceededPayment(enrollment.getUserId(), enrollment.getCourseId());
    }

    private CourseProgressDto progressOf(Enrollment enrollment, Long courseId) {
        long total = courseService.contentCount(courseId);
        List<Long> completedIds = progressRepository.findByEnrollmentId(enrollment.getId()).stream()
                .map(Progress::getContentId)
                .toList();
        return new CourseProgressDto(courseId, (int) total, completedIds.size(),
                percent(completedIds.size(), total), completedIds);
    }

    private EnrollmentDto toDto(Enrollment enrollment) {
        CourseSummaryDto course = courseService.summary(enrollment.getCourseId());
        long total = courseService.contentCount(enrollment.getCourseId());
        long completed = progressRepository.countByEnrollmentId(enrollment.getId());
        Instant enrolledAt = enrollment.getEnrolledAt();
        return new EnrollmentDto(course.id(), course.slug(), course.title(), enrollment.getStatus().name(),
                (int) total, (int) completed, percent(completed, total), enrolledAt);
    }

    private static int percent(long completed, long total) {
        return total == 0 ? 0 : (int) Math.round(100.0 * completed / total);
    }
}
