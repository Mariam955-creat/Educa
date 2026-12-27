package com.educa.backend.config;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.educa.backend.config.DemoCatalog.LessonExtraSpec;
import com.educa.backend.config.DemoCatalog.QuestionSpec;
import com.educa.backend.course.Chapter;
import com.educa.backend.course.Content;
import com.educa.backend.course.Course;
import com.educa.backend.course.CourseRepository;
import com.educa.backend.quiz.AnswerOption;
import com.educa.backend.quiz.Quiz;
import com.educa.backend.quiz.QuizAttemptRepository;
import com.educa.backend.quiz.QuizAttemptService;
import com.educa.backend.quiz.QuizRepository;
import com.educa.backend.quiz.QuizType;
import com.educa.backend.quiz.dto.AttemptSubmission;
import com.educa.backend.quiz.dto.AttemptSubmission.AnswerSubmission;
import com.educa.backend.storage.StorageService;

/**
 * Leçons de démo enrichies ({@code demo/lesson-extras.json}) : photo avec légende, exercice corrigé, test de leçon,
 * sur une partie des leçons seulement — pour montrer que le formateur choisit ses supports. Idempotent : n'ajoute
 * que ce qui manque, donc s'applique aussi à une base déjà remplie. Si l'apprenante diplômée suit le cours, elle
 * réussit les tests ajoutés, pour que son parcours certifié reste complet.
 */
@Component
@Profile("dev")
class DemoLessonSeeder {

    private static final Logger log = LoggerFactory.getLogger(DemoLessonSeeder.class);

    private final CourseRepository courseRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository attemptRepository;
    private final QuizAttemptService quizAttemptService;
    private final StorageService storageService;

    DemoLessonSeeder(CourseRepository courseRepository, QuizRepository quizRepository,
                     QuizAttemptRepository attemptRepository, QuizAttemptService quizAttemptService,
                     StorageService storageService) {
        this.courseRepository = courseRepository;
        this.quizRepository = quizRepository;
        this.attemptRepository = attemptRepository;
        this.quizAttemptService = quizAttemptService;
        this.storageService = storageService;
    }

    /** Appelé dans la transaction de {@link DevDataInitializer}, après la création des cours. */
    void seed(Long graduateId, String certifiedSlug) {
        int added = 0;
        for (LessonExtraSpec extra : DemoCatalog.lessonExtras()) {
            Course course = courseRepository.findBySlug(extra.slug()).orElse(null);
            Content lesson = course == null ? null : lesson(course, extra.chapter(), extra.lesson());
            if (lesson == null) {
                continue;
            }
            if (extra.caption() != null && !lesson.hasImage()) {
                lesson.setImageKey(storageService.store(DemoCatalog.cover(extra.slug()), "contents/" + lesson.getId(), "jpg"));
                lesson.setImageType("image/jpeg");
                lesson.setImageCaption(extra.caption());
                added++;
            }
            if (extra.exercise() != null && lesson.getExerciseBody() == null) {
                lesson.setExerciseBody(extra.exercise());
                lesson.setExerciseSolution(extra.solution());
                added++;
            }
            if (extra.test() != null && !quizRepository.existsByContentIdAndType(lesson.getId(), QuizType.LESSON_TEST)) {
                Quiz test = lessonTest(course, lesson, extra.test());
                if (extra.slug().equals(certifiedSlug)) {
                    passFor(graduateId, test);
                }
                added++;
            }
        }
        if (added > 0) {
            log.info("Leçons de démo enrichies : {} support(s) ou test(s) ajouté(s)", added);
        }
    }

    private static Content lesson(Course course, int chapterPosition, int lessonPosition) {
        return course.getChapters().stream()
                .filter(ch -> ch.getPosition() == chapterPosition)
                .map(Chapter::getContents)
                .flatMap(List::stream)
                .filter(c -> c.getPosition() == lessonPosition)
                .findFirst()
                .orElse(null);
    }

    private Quiz lessonTest(Course course, Content lesson, List<QuestionSpec> questions) {
        Quiz quiz = new Quiz();
        quiz.setType(QuizType.LESSON_TEST);
        quiz.setCourseId(course.getId());
        quiz.setChapterId(lesson.getChapter().getId());
        quiz.setContentId(lesson.getId());
        quiz.setTitle("Test — " + lesson.getTitle());
        quiz.setPassThreshold(50);
        int position = 1;
        for (QuestionSpec spec : questions) {
            quiz.addQuestion(DevDataInitializer.question(spec, position++));
        }
        return quizRepository.save(quiz);
    }

    /** Réussite du test par l'apprenante diplômée, si elle n'y a pas encore répondu. */
    private void passFor(Long userId, Quiz quiz) {
        if (userId == null || attemptRepository.existsByUserIdAndQuizId(userId, quiz.getId())) {
            return;
        }
        try {
            List<AnswerSubmission> answers = quiz.getQuestions().stream()
                    .map(q -> new AnswerSubmission(q.getId(),
                            q.getOptions().stream().filter(AnswerOption::isCorrect).map(AnswerOption::getId).toList()))
                    .toList();
            quizAttemptService.submit(userId, quiz.getId(), new AttemptSubmission(answers));
        } catch (RuntimeException e) {
            log.warn("Test de démo non passé pour l'apprenante diplômée : {}", e.getMessage());
        }
    }
}
