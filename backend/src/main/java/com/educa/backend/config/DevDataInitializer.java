package com.educa.backend.config;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.certificate.CertificateService;
import com.educa.backend.config.DemoCatalog.ChapterSpec;
import com.educa.backend.config.DemoCatalog.CourseSpec;
import com.educa.backend.config.DemoCatalog.QuestionSpec;
import com.educa.backend.config.DemoCatalog.ReviewSpec;
import com.educa.backend.course.Chapter;
import com.educa.backend.course.Content;
import com.educa.backend.course.ContentType;
import com.educa.backend.course.Course;
import com.educa.backend.course.CourseRepository;
import com.educa.backend.course.CourseReviewStatus;
import com.educa.backend.enrollment.EnrollmentService;
import com.educa.backend.payment.PaymentService;
import com.educa.backend.quiz.AnswerOption;
import com.educa.backend.quiz.Question;
import com.educa.backend.quiz.QuestionType;
import com.educa.backend.quiz.Quiz;
import com.educa.backend.quiz.QuizAttemptService;
import com.educa.backend.quiz.QuizRepository;
import com.educa.backend.quiz.QuizType;
import com.educa.backend.quiz.dto.AttemptSubmission;
import com.educa.backend.quiz.dto.AttemptSubmission.AnswerSubmission;
import com.educa.backend.rating.RatingService;
import com.educa.backend.storage.StorageService;
import com.educa.backend.user.Role;
import com.educa.backend.user.RoleName;
import com.educa.backend.user.RoleRepository;
import com.educa.backend.user.User;
import com.educa.backend.user.UserRepository;

/**
 * Données de démonstration au démarrage (profil {@code dev} uniquement).
 *
 * <p>Contenu seedé :
 * <ul>
 *   <li>les comptes (mot de passe commun {@code password123}) : admin, formateurs, apprenants, un abonné et un
 *       apprenant « diplômé » qui possède déjà un certificat ;</li>
 *   <li>les cours de {@link DemoCatalog} : publiés et payants, avec photo de couverture, 3 chapitres, un contrôle
 *       par chapitre, un examen final et des avis. Un cours n'est créé que si son slug n'existe pas ;</li>
 *   <li>le parcours complet du compte « diplômé » sur le cours Git (achat enregistré → inscription → 100 % →
 *       contrôles → examen final réussi → certificat émis), joué via les services réels ;</li>
 *   <li>la démo des licences école ({@link DemoSchoolSeeder}) ;</li>
 *   <li>la démo des témoignages ({@link DemoTestimonialSeeder}) ;</li>
 *   <li>des leçons enrichies — photo, exercice corrigé, test de leçon ({@link DemoLessonSeeder}).</li>
 * </ul>
 */
@Component
@Profile("dev")
public class DevDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevDataInitializer.class);
    private static final String DEMO_PASSWORD = "password123";
    private static final String CERTIFIED_COURSE_SLUG = "git-et-github-travailler-en-equipe";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final CourseRepository courseRepository;
    private final QuizRepository quizRepository;
    private final EnrollmentService enrollmentService;
    private final QuizAttemptService quizAttemptService;
    private final CertificateService certificateService;
    private final PaymentService paymentService;
    private final RatingService ratingService;
    private final StorageService storageService;
    private final DemoSchoolSeeder schoolSeeder;
    private final DemoTestimonialSeeder testimonialSeeder;
    private final DemoLessonSeeder lessonSeeder;

    public DevDataInitializer(UserRepository userRepository, RoleRepository roleRepository,
                              PasswordEncoder passwordEncoder, CourseRepository courseRepository,
                              QuizRepository quizRepository, EnrollmentService enrollmentService,
                              QuizAttemptService quizAttemptService, CertificateService certificateService,
                              PaymentService paymentService, RatingService ratingService,
                              StorageService storageService, DemoSchoolSeeder schoolSeeder,
                              DemoTestimonialSeeder testimonialSeeder, DemoLessonSeeder lessonSeeder) {
        this.lessonSeeder = lessonSeeder;
        this.schoolSeeder = schoolSeeder;
        this.testimonialSeeder = testimonialSeeder;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.courseRepository = courseRepository;
        this.quizRepository = quizRepository;
        this.enrollmentService = enrollmentService;
        this.quizAttemptService = quizAttemptService;
        this.certificateService = certificateService;
        this.paymentService = paymentService;
        this.ratingService = ratingService;
        this.storageService = storageService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        User admin = seedUser("admin@educa.dev", "Admin Démo", RoleName.ADMIN);
        User instructor = seedUser("formateur@educa.dev", "Karim Formateur", RoleName.INSTRUCTOR);
        seedUser("apprenant@educa.dev", "Amina Apprenante", RoleName.LEARNER);
        User graduate = seedUser("diplome@educa.dev", "Sara Diplômée", RoleName.LEARNER);
        // Abonné : accès à tous les cours payants sans achat à l'unité (pass de 30 jours renouvelé au démarrage si expiré)
        User subscriber = seedUser("abonne@educa.dev", "Moussa Abonné", RoleName.LEARNER);
        paymentService.recordDemoSubscription(subscriber.getId());

        User designer = seedUser("claire@educa.dev", "Claire Dubois", RoleName.INSTRUCTOR);
        User manager = seedUser("ousmane@educa.dev", "Ousmane Diallo", RoleName.INSTRUCTOR);
        User trainer = seedUser("hannah@educa.dev", "Hannah Janssens", RoleName.INSTRUCTOR);
        User spanishTeacher = seedUser("diego@educa.dev", "Diego Morales", RoleName.INSTRUCTOR);
        Map<String, User> owners = Map.of(
                "karim", instructor, "claire", designer, "ousmane", manager, "hannah", trainer,
                "diego", spanishTeacher);
        List<CourseSpec> catalog = DemoCatalog.load();
        for (CourseSpec spec : catalog) {
            seedCourse(owners.get(spec.owner()), spec);
            if (spec.promo() != null) {
                seedDemoPromotion(spec.slug(), spec.promo());
            }
        }
        courseRepository.findBySlug(CERTIFIED_COURSE_SLUG).ifPresent(course -> seedCertifiedLearner(graduate, course));
        lessonSeeder.seed(graduate.getId(), CERTIFIED_COURSE_SLUG);

        seedInstructorProfile(instructor, "Développeur full-stack, formateur depuis 2015", """
                Ingénieur logiciel pendant dix ans (Java, Python, bases de données), j'enseigne aujourd'hui \
                la programmation à des débutants comme à des développeurs en reconversion. Mes cours vont à \
                l'essentiel : un concept, un exemple concret, un exercice.""", "FR");
        seedInstructorProfile(designer, "Designer UI/UX et intégratrice web", """
                Designer produit depuis huit ans, j'ai conçu des interfaces pour des start-up et des services \
                publics. J'apprends à créer des pages claires et accessibles, du croquis au code HTML et CSS.""",
                "BE");
        seedInstructorProfile(manager, "Consultant en marketing et gestion de projet", """
                Chef de projet puis consultant, j'accompagne des PME à Dakar et à Paris dans leur organisation \
                et leur présence en ligne. Mes cours partent de cas réels : un tableau Excel, un sprint, une \
                campagne.""", "SN");
        seedInstructorProfile(trainer, "Formatrice en anglais professionnel", """
                Formatrice en entreprise depuis douze ans, j'aide les équipes à écrire, téléphoner et présenter en \
                anglais. Peu de grammaire, beaucoup de mises en situation tirées de vraies réunions.""",
                "NL");
        seedInstructorProfile(spanishTeacher, "Professeur d'espagnol", """
                J'enseigne l'espagnol à des adultes débutants depuis neuf ans. Mes élèves parlent dès le premier \
                cours, avec des situations simples : un café, une gare, une rencontre.""", "ES");
        seedReviews(catalog);
        // Licences école : cours ouverts aux écoles, une école, son gestionnaire et ses élèves
        schoolSeeder.seed(seedUser(DemoSchoolSeeder.MANAGER_EMAIL, "Aïssatou Ndiaye", RoleName.LEARNER));
        // Témoignages : six publiés (dont trois mis en avant) et un en attente de relecture
        testimonialSeeder.seed(admin.getId());
    }

    /**
     * Promotion de démo (prix barré) valable 14 jours : posée si le cours n'en a pas, ou si la précédente est
     * terminée, pour que la démo montre toujours des prix promotionnels. Une promotion en cours n'est pas touchée.
     */
    private void seedDemoPromotion(String slug, String promoPrice) {
        Instant now = Instant.now();
        courseRepository.findBySlug(slug)
                .filter(course -> !course.isPromoActive(now))
                .ifPresent(course -> {
                    course.setPromoPrice(new BigDecimal(promoPrice));
                    course.setPromoEndsAt(now.plus(14, ChronoUnit.DAYS));
                    log.info("Promotion de démo : « {} » {} € au lieu de {} €", course.getTitle(), promoPrice, course.getPrice());
                });
    }

    private User seedUser(String email, String fullName, RoleName roleName) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            Role role = roleRepository.findByName(roleName)
                    .orElseThrow(() -> new IllegalStateException("Rôle absent : " + roleName));
            User user = new User();
            user.setEmail(email);
            user.setPasswordHash(passwordEncoder.encode(DEMO_PASSWORD));
            user.setFullName(fullName);
            user.setPreferredLanguage("fr");
            user.addRole(role);
            User saved = userRepository.save(user);
            log.info("Compte de démo : {} ({}) / {}", email, roleName, DEMO_PASSWORD);
            return saved;
        });
    }

    // ---------- Cours du catalogue ----------

    /** Crée le cours décrit par {@code spec}, sa couverture et ses quiz s'il n'existe pas déjà (idempotent). */
    private void seedCourse(User owner, CourseSpec spec) {
        if (courseRepository.existsBySlug(spec.slug())) {
            return;
        }
        Course course = new Course();
        course.setInstructorId(owner.getId());
        course.setTitle(spec.title());
        course.setSlug(spec.slug());
        course.setSubtitle(spec.subtitle());
        course.setDescription(spec.description());
        course.setCategory(spec.category());
        course.setLevel(spec.level());
        course.setDurationHours(new BigDecimal(spec.hours()));
        course.setObjectives(String.join("\n", spec.objectives()));
        course.setPrerequisites(String.join("\n", spec.prerequisites()));
        course.setTargetAudience(spec.audience());
        course.setLanguage("fr");
        course.setPublished(true);
        course.setReviewStatus(CourseReviewStatus.APPROVED);
        course.setPrice(new BigDecimal(spec.price()));
        int chapterPosition = 1;
        for (ChapterSpec chapterSpec : spec.chapters()) {
            Chapter chapter = new Chapter();
            chapter.setTitle(chapterSpec.title());
            chapter.setPosition(chapterPosition++);
            int lessonPosition = 1;
            for (List<String> lesson : chapterSpec.lessons()) {
                chapter.addContent(textContent(lesson.get(0), lessonPosition++, lesson.get(1)));
            }
            course.addChapter(chapter);
        }
        course = courseRepository.save(course);
        course.setCoverImageKey(storageService.store(DemoCatalog.cover(spec.slug()), "covers/" + course.getId(), "jpg"));
        course.setCoverImageType("image/jpeg");

        for (int i = 0; i < spec.chapters().size(); i++) {
            Chapter chapter = course.getChapters().get(i);
            Quiz control = quiz(QuizType.CONTROL, course, "Contrôle — " + chapter.getTitle(), spec.chapters().get(i).quiz());
            control.setChapterId(chapter.getId());
            quizRepository.save(control);
        }
        Quiz exam = quiz(QuizType.FINAL_EXAM, course, "Examen final — " + course.getTitle(), spec.exam());
        exam.setMaxAttempts(3);
        quizRepository.save(exam);
        log.info("Cours de démo créé : « {} » ({} €)", course.getTitle(), spec.price());
    }

    // ---------- Parcours complet du compte « diplômé » ----------

    /**
     * Rejoue le parcours d'un apprenant sur {@code course} via les services réels : inscription,
     * complétion de tous les contenus, réussite du contrôle puis de l'examen final. La note pondérée
     * atteignant le seuil, un certificat est émis. Idempotent (ne fait rien si le certificat existe).
     * Toute erreur est seulement loguée : le seed de démo ne doit jamais empêcher le démarrage.
     */
    private void seedCertifiedLearner(User learner, Course course) {
        if (certificateService.certificateIdFor(learner.getId(), course.getId()) != null) {
            return;
        }
        try {
            if (!enrollmentService.isEnrolled(learner.getId(), course.getId())) {
                if (course.getPrice().signum() > 0) {
                    paymentService.recordDemoPurchase(learner.getId(), course.getId());
                }
                enrollmentService.enroll(learner.getId(), course.getId());
            }
            for (Chapter chapter : course.getChapters()) {
                for (Content content : chapter.getContents()) {
                    enrollmentService.completeContent(learner.getId(), content.getId());
                }
            }
            for (Quiz control : quizRepository.findByCourseIdAndTypeOrderByIdAsc(course.getId(), QuizType.CONTROL)) {
                quizAttemptService.submit(learner.getId(), control.getId(), allCorrectSubmission(control.getId()));
            }
            Quiz exam = quizRepository.findByCourseIdAndType(course.getId(), QuizType.FINAL_EXAM).orElse(null);
            if (exam != null) {
                quizAttemptService.submit(learner.getId(), exam.getId(), allCorrectSubmission(exam.getId()));
            }
            Long certificateId = certificateService.certificateIdFor(learner.getId(), course.getId());
            log.info("Parcours de démo joué pour {} sur « {} » — certificat {}",
                    learner.getEmail(), course.getTitle(),
                    certificateId != null ? "#" + certificateId : "non émis");
        } catch (RuntimeException e) {
            log.warn("Seed du parcours certifié ignoré ({}) : {}", learner.getEmail(), e.getMessage());
        }
    }

    /** Soumission qui coche exactement les bonnes réponses de chaque question du quiz. */
    private AttemptSubmission allCorrectSubmission(Long quizId) {
        Quiz quiz = quizRepository.findById(quizId).orElseThrow();
        List<AnswerSubmission> answers = quiz.getQuestions().stream()
                .map(question -> new AnswerSubmission(question.getId(),
                        question.getOptions().stream()
                                .filter(AnswerOption::isCorrect)
                                .map(AnswerOption::getId)
                                .toList()))
                .toList();
        return new AttemptSubmission(answers);
    }

    // ---------- Profil du formateur, avis ----------

    private void seedInstructorProfile(User instructor, String headline, String bio, String country) {
        if (instructor.getHeadline() != null) {
            return; // déjà renseigné (seed précédent ou saisie dans « Mon profil »)
        }
        instructor.setHeadline(headline);
        instructor.setBio(bio);
        if (instructor.getCountry() == null) {
            instructor.setCountry(country);
        }
        userRepository.save(instructor);
    }

    /**
     * Chaque avis passe par le parcours réel : achat, inscription, contenus suivis (au-delà des 70 % requis),
     * puis {@link RatingService#rate} — mêmes règles qu'un apprenant. Idempotent : un avis existant est conservé.
     */
    private void seedReviews(List<CourseSpec> catalog) {
        List<User> reviewers = List.of(
                seedUser("lucas@educa.dev", "Lucas Martin", RoleName.LEARNER),
                seedUser("fatou@educa.dev", "Fatou Ndiaye", RoleName.LEARNER),
                seedUser("julie@educa.dev", "Julie Peeters", RoleName.LEARNER),
                seedUser("mehdi@educa.dev", "Mehdi Benali", RoleName.LEARNER),
                seedUser("sophie@educa.dev", "Sophie Wagner", RoleName.LEARNER));
        for (CourseSpec course : catalog) {
            for (ReviewSpec spec : course.reviews()) {
                User reviewer = reviewers.stream()
                        .filter(u -> u.getEmail().startsWith(spec.by() + "@"))
                        .findFirst()
                        .orElseThrow();
                courseRepository.findBySlug(course.slug()).ifPresent(c -> seedReview(reviewer, c, spec));
            }
        }
    }

    private void seedReview(User reviewer, Course course, ReviewSpec spec) {
        try {
            if (ratingService.get(course.getId(), reviewer.getId()).myStars() != null) {
                return;
            }
            if (!enrollmentService.isEnrolled(reviewer.getId(), course.getId())) {
                if (course.getPrice().signum() > 0) {
                    paymentService.recordDemoPurchase(reviewer.getId(), course.getId());
                }
                enrollmentService.enroll(reviewer.getId(), course.getId());
            }
            for (Chapter chapter : course.getChapters()) {
                for (Content content : chapter.getContents()) {
                    enrollmentService.completeContent(reviewer.getId(), content.getId());
                }
            }
            ratingService.rate(course.getId(), reviewer.getId(), spec.stars(), spec.text());
        } catch (RuntimeException e) {
            log.warn("Avis de démo ignoré ({} sur « {} ») : {}", reviewer.getEmail(), course.getTitle(), e.getMessage());
        }
    }

    // ---------- fabriques ----------

    private static Quiz quiz(QuizType type, Course course, String title, List<QuestionSpec> questions) {
        Quiz quiz = new Quiz();
        quiz.setType(type);
        quiz.setCourseId(course.getId());
        quiz.setTitle(title);
        quiz.setPassThreshold(50);
        int position = 1;
        for (QuestionSpec spec : questions) {
            quiz.addQuestion(question(spec, position++));
        }
        return quiz;
    }

    static Question question(QuestionSpec spec, int position) {
        Question question = new Question();
        question.setStatement(spec.q());
        question.setPoints(1);
        question.setPosition(position);
        if (spec.tf() != null) {
            question.setType(QuestionType.TRUE_FALSE);
            question.addOption(option("Vrai", spec.tf(), 1));
            question.addOption(option("Faux", !spec.tf(), 2));
            return question;
        }
        question.setType(spec.ok().size() > 1 ? QuestionType.MULTIPLE_CHOICE : QuestionType.SINGLE_CHOICE);
        // Ordre mélangé mais stable d'une base à l'autre : la bonne réponse n'est pas toujours la première
        List<String> labels = new ArrayList<>(spec.ok());
        labels.addAll(spec.ko());
        Collections.shuffle(labels, new Random(spec.q().hashCode()));
        int optionPosition = 1;
        for (String label : labels) {
            question.addOption(option(label, spec.ok().contains(label), optionPosition++));
        }
        return question;
    }

    private static AnswerOption option(String label, boolean correct, int position) {
        AnswerOption option = new AnswerOption();
        option.setLabel(label);
        option.setCorrect(correct);
        option.setPosition(position);
        return option;
    }

    private static Content textContent(String title, int position, String body) {
        Content content = new Content();
        content.setType(ContentType.TEXT);
        content.setTitle(title);
        content.setPosition(position);
        content.setTextBody(body);
        return content;
    }
}
