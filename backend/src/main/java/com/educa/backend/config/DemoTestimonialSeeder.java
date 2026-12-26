package com.educa.backend.config;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.educa.backend.testimonial.Testimonial;
import com.educa.backend.testimonial.TestimonialAudience;
import com.educa.backend.testimonial.TestimonialRepository;
import com.educa.backend.testimonial.TestimonialStatus;
import com.educa.backend.user.UserRepository;

/**
 * Démo du module « Témoignages » (profil {@code dev}) : six témoignages publiés (trois mis en avant pour l'accueil,
 * un par profil ; un en anglais pour montrer l'ordre par langue) et un en attente de relecture, pour la page admin.
 * Rejoué seulement si aucun témoignage n'existe ; un auteur absent est ignoré.
 */
@Component
@Profile("dev")
class DemoTestimonialSeeder {

    private static final Logger log = LoggerFactory.getLogger(DemoTestimonialSeeder.class);

    private record Spec(String email, TestimonialAudience audience, int stars, String language, String body,
            TestimonialStatus status, int featuredPosition) {
    }

    private static final List<Spec> SPECS = List.of(
            new Spec("diplome@educa.dev", TestimonialAudience.LEARNER, 5, "fr", """
                    Je n'avais jamais écrit une ligne de code. Les chapitres courts et les contrôles m'ont fait \
                    avancer à mon rythme, le soir après le travail. Mon certificat Python est maintenant sur mon CV \
                    et m'a aidée à décrocher un stage.""", TestimonialStatus.APPROVED, 1),
            new Spec("formateur@educa.dev", TestimonialAudience.INSTRUCTOR, 5, "fr", """
                    Publier un cours sur Omnia est simple : chapitres, contrôles, examen final, tout est guidé. \
                    La relecture par l'équipe m'a aidé à améliorer mes énoncés, et je suis mes ventes et les avis \
                    de mes apprenants au même endroit.""", TestimonialStatus.APPROVED, 2),
            new Spec(DemoSchoolSeeder.MANAGER_EMAIL, TestimonialAudience.SCHOOL, 5, "fr", """
                    Nos élèves de troisième et de seconde suivent les cours de programmation et de cybersécurité \
                    avec leurs propres identifiants. Le tableau de bord me montre en un coup d'œil qui avance et \
                    qui a besoin d'un coup de pouce.""", TestimonialStatus.APPROVED, 3),
            new Spec("lucas@educa.dev", TestimonialAudience.LEARNER, 4, "fr", """
                    Cours clairs et exercices utiles. L'assistant pédagogique répond vite quand je bloque sur un \
                    contrôle, sans me donner la réponse toute faite.""", TestimonialStatus.APPROVED, 0),
            new Spec("hannah@educa.dev", TestimonialAudience.INSTRUCTOR, 5, "en", """
                    Teaching on Omnia lets me reach learners in four languages. The course editor is easy to use \
                    and the translation tab means one course can serve French, English, German and Dutch \
                    speakers.""", TestimonialStatus.APPROVED, 0),
            new Spec("fatou@educa.dev", TestimonialAudience.LEARNER, 5, "fr", """
                    J'ai pris l'abonnement pour suivre plusieurs cours le même mois : Excel puis gestion de \
                    projet. Les certificats vérifiables rassurent les recruteurs.""", TestimonialStatus.APPROVED, 0),
            new Spec("mehdi@educa.dev", TestimonialAudience.LEARNER, 4, "fr", """
                    Très bonne expérience sur le cours de réseaux. J'aurais aimé un peu plus de vidéos, mais les \
                    quiz sont bien pensés.""", TestimonialStatus.PENDING, 0));

    private final TestimonialRepository testimonialRepository;
    private final UserRepository userRepository;

    DemoTestimonialSeeder(TestimonialRepository testimonialRepository, UserRepository userRepository) {
        this.testimonialRepository = testimonialRepository;
        this.userRepository = userRepository;
    }

    void seed(Long adminId) {
        if (testimonialRepository.count() > 0) {
            return;
        }
        Instant now = Instant.now();
        int created = 0;
        for (int i = 0; i < SPECS.size(); i++) {
            Spec spec = SPECS.get(i);
            var user = userRepository.findByEmailIgnoreCase(spec.email());
            if (user.isEmpty()) {
                continue;
            }
            Testimonial t = new Testimonial();
            t.setUserId(user.get().getId());
            t.setAudience(spec.audience());
            t.setBody(spec.body());
            t.setStars((short) spec.stars());
            t.setLanguage(spec.language());
            t.setConsentAt(now.minus(Duration.ofDays(20 - i)));
            t.setStatus(spec.status());
            if (spec.status() == TestimonialStatus.APPROVED) {
                t.setReviewedAt(now.minus(Duration.ofDays(15 - i)));
                t.setReviewedBy(adminId);
                t.setFeatured(spec.featuredPosition() > 0);
                t.setPosition(spec.featuredPosition());
            }
            testimonialRepository.save(t);
            created++;
        }
        log.info("Démo témoignages : {} témoignage(s) créé(s)", created);
    }
}
