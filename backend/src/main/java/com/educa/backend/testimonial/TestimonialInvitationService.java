package com.educa.backend.testimonial;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.educa.backend.certificate.CertificateIssuedEvent;
import com.educa.backend.config.EducaProperties;
import com.educa.backend.course.CoursePublishedEvent;
import com.educa.backend.notification.EmailService;
import com.educa.backend.notification.NotificationService;
import com.educa.backend.notification.NotificationType;
import com.educa.backend.school.SchoolLicenseActivatedEvent;
import com.educa.backend.user.UserService;
import com.educa.backend.user.dto.UserDto;

/**
 * Invitation à témoigner, une seule fois par compte, au moment où il devient éligible : premier certificat
 * (apprenant), premier cours publié (formateur), première licence (gestionnaire d'école). Les évènements sont
 * écoutés dans la transaction qui les publie ; une erreur ici est journalisée et ne bloque jamais l'action
 * d'origine (le certificat, la publication ou la licence restent acquis). L'email part après validation.
 */
@Service
public class TestimonialInvitationService {

    private static final Logger log = LoggerFactory.getLogger(TestimonialInvitationService.class);

    private final TestimonialInvitationRepository invitations;
    private final TestimonialRepository testimonials;
    private final TestimonialService testimonialService;
    private final UserService userService;
    private final NotificationService notificationService;
    private final EmailService emailService;
    private final String publicBaseUrl;

    public TestimonialInvitationService(TestimonialInvitationRepository invitations,
            TestimonialRepository testimonials, TestimonialService testimonialService, UserService userService,
            NotificationService notificationService, EmailService emailService, EducaProperties properties) {
        this.invitations = invitations;
        this.testimonials = testimonials;
        this.testimonialService = testimonialService;
        this.userService = userService;
        this.notificationService = notificationService;
        this.emailService = emailService;
        this.publicBaseUrl = properties.publicBaseUrl();
    }

    @EventListener
    public void onCertificateIssued(CertificateIssuedEvent event) {
        safely(event.userId(), TestimonialAudience.LEARNER);
    }

    @EventListener
    public void onCoursePublished(CoursePublishedEvent event) {
        safely(event.instructorId(), TestimonialAudience.INSTRUCTOR);
    }

    @EventListener
    public void onSchoolLicenseActivated(SchoolLicenseActivatedEvent event) {
        safely(event.managerUserId(), TestimonialAudience.SCHOOL);
    }

    private void safely(Long userId, TestimonialAudience audience) {
        try {
            invite(userId, audience);
        } catch (RuntimeException e) {
            log.warn("Invitation à témoigner non envoyée (compte {}) : {}", userId, e.getMessage());
        }
    }

    /**
     * Invite ce compte s'il est éligible, n'a pas de témoignage et n'a jamais été invité. Volontairement sans
     * {@code @Transactional} : appelé dans la transaction de l'action d'origine, une erreur interceptée ici ne doit
     * pas la marquer « à annuler ».
     */
    public boolean invite(Long userId, TestimonialAudience audience) {
        if (userId == null || invitations.existsById(userId) || testimonials.findByUserId(userId).isPresent()
                || !testimonialService.allowedAudiences(userId).contains(audience)) {
            return false;
        }
        TestimonialInvitation invitation = new TestimonialInvitation();
        invitation.setUserId(userId);
        invitation.setAudience(audience);
        invitations.save(invitation);
        notificationService.notify(userId, NotificationType.TESTIMONIAL_INVITE, null, audience.name(),
                "/account/testimonial");
        UserDto user = userService.getById(userId);
        if (user.emailNotifications()) {
            Runnable send = () -> emailService.send(user.email(), user.preferredLanguage(), "testimonialInvite",
                    user.fullName(), publicBaseUrl + "/account/testimonial");
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        send.run();
                    }
                });
            } else {
                send.run();
            }
        }
        return true;
    }
}
