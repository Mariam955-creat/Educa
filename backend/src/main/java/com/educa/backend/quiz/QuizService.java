package com.educa.backend.quiz;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.course.Chapter;
import com.educa.backend.course.ChapterService;
import com.educa.backend.course.CourseService;
import com.educa.backend.translation.TranslationService;
import com.educa.backend.enrollment.EnrollmentService;
import com.educa.backend.security.CurrentUser;
import com.educa.backend.quiz.dto.OptionRequest;
import com.educa.backend.quiz.dto.QuestionRequest;
import com.educa.backend.quiz.dto.QuizRequest;
import com.educa.backend.quiz.dto.QuizViewDto;
import com.educa.backend.quiz.dto.QuizViewDto.OptionViewDto;
import com.educa.backend.quiz.dto.QuizViewDto.QuestionViewDto;

@Service
public class QuizService {

    private final QuizRepository quizRepository;
    private final QuestionRepository questionRepository;
    private final CourseService courseService;
    private final ChapterService chapterService;
    private final EnrollmentService enrollmentService;
    private final QuizUnlockService unlockService;
    private final com.educa.backend.course.ContentService contentService;

    private final TranslationService translations;

    public QuizService(QuizRepository quizRepository, QuestionRepository questionRepository,
                       CourseService courseService, ChapterService chapterService,
                       EnrollmentService enrollmentService, QuizUnlockService unlockService,
                       com.educa.backend.course.ContentService contentService, TranslationService translations) {
        this.translations = translations;
        this.contentService = contentService;
        this.quizRepository = quizRepository;
        this.questionRepository = questionRepository;
        this.courseService = courseService;
        this.chapterService = chapterService;
        this.enrollmentService = enrollmentService;
        this.unlockService = unlockService;
    }

    /**
     * Vue d'un quiz pour l'utilisateur courant : version complète pour le
     * propriétaire / ADMIN, version sans les bonnes réponses pour l'apprenant inscrit.
     * Toute la lecture (collections lazy) se fait dans cette transaction.
     */
    @Transactional(readOnly = true)
    public QuizViewDto getViewForCurrentUser(Long quizId) {
        return getViewForCurrentUser(quizId, null);
    }

    /**
     * Idem ; pour l'apprenant, titre, énoncés et réponses traduits dans {@code lang} (traduction automatique,
     * cours publiés). Le propriétaire voit toujours l'original, qu'il modifie.
     */
    @Transactional(readOnly = true)
    public QuizViewDto getViewForCurrentUser(Long quizId, String lang) {
        Quiz quiz = requireQuiz(quizId);
        if (courseService.isOwnerOrAdmin(quiz.getCourseId())) {
            return toView(quiz, true);
        }
        Long userId = CurrentUser.id();
        enrollmentService.requireCourseAccess(userId, quiz.getCourseId());
        if (quiz.getType() == QuizType.FINAL_EXAM
                && !unlockService.isFinalExamUnlocked(userId, quiz.getCourseId())) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "L'examen final se débloque à 100 % de progression");
        }
        return localize(toView(quiz, false), quiz.getCourseId(), lang);
    }

    // ---------- CRUD quiz (formateur propriétaire / ADMIN) ----------

    @Transactional
    public QuizViewDto createControlQuiz(Long chapterId, QuizRequest request) {
        Chapter chapter = chapterService.requireOwned(chapterId);
        if (quizRepository.existsByChapterIdAndType(chapterId, QuizType.CONTROL)) {
            throw new ApiException(HttpStatus.CONFLICT, "Ce chapitre a déjà un contrôle");
        }
        Quiz quiz = new Quiz();
        quiz.setType(QuizType.CONTROL);
        quiz.setCourseId(chapter.getCourse().getId());
        quiz.setChapterId(chapterId);
        quiz.setTitle(request.title().trim());
        quiz.setPassThreshold(request.passThreshold() != null ? request.passThreshold() : 50);
        quiz.setMaxAttempts(request.maxAttempts());
        return toView(quizRepository.save(quiz), true);
    }

    /** Test d'une leçon : un seul par leçon, rattaché aussi au chapitre de la leçon. */
    @Transactional
    public QuizViewDto createLessonTest(Long contentId, QuizRequest request) {
        com.educa.backend.course.Content lesson = contentService.requireOwned(contentId);
        if (quizRepository.existsByContentIdAndType(contentId, QuizType.LESSON_TEST)) {
            throw new ApiException(HttpStatus.CONFLICT, "Cette leçon a déjà un test");
        }
        Quiz quiz = new Quiz();
        quiz.setType(QuizType.LESSON_TEST);
        quiz.setCourseId(lesson.getChapter().getCourse().getId());
        quiz.setChapterId(lesson.getChapter().getId());
        quiz.setContentId(contentId);
        quiz.setTitle(request.title().trim());
        quiz.setPassThreshold(request.passThreshold() != null ? request.passThreshold() : 50);
        quiz.setMaxAttempts(request.maxAttempts());
        return toView(quizRepository.save(quiz), true);
    }

    @Transactional
    public QuizViewDto createFinalExam(Long courseId, QuizRequest request) {
        courseService.requireOwned(courseId);
        if (quizRepository.existsByCourseIdAndType(courseId, QuizType.FINAL_EXAM)) {
            throw new ApiException(HttpStatus.CONFLICT, "Ce cours a déjà un examen final");
        }
        Quiz quiz = new Quiz();
        quiz.setType(QuizType.FINAL_EXAM);
        quiz.setCourseId(courseId);
        quiz.setTitle(request.title().trim());
        quiz.setPassThreshold(request.passThreshold() != null ? request.passThreshold() : 50);
        quiz.setMaxAttempts(request.maxAttempts() != null ? request.maxAttempts() : 3);
        return toView(quizRepository.save(quiz), true);
    }

    @Transactional
    public QuizViewDto updateQuiz(Long quizId, QuizRequest request) {
        Quiz quiz = requireOwned(quizId);
        quiz.setTitle(request.title().trim());
        if (request.passThreshold() != null) {
            quiz.setPassThreshold(request.passThreshold());
        }
        quiz.setMaxAttempts(request.maxAttempts());
        return toView(quiz, true);
    }

    @Transactional
    public void deleteQuiz(Long quizId) {
        quizRepository.delete(requireOwned(quizId));
    }

    @Transactional
    public QuizViewDto addQuestion(Long quizId, QuestionRequest request) {
        Quiz quiz = requireOwned(quizId);
        validateOptions(request);
        if (questionRepository.existsByQuizIdAndPosition(quizId, request.position())) {
            throw new ApiException(HttpStatus.CONFLICT, "Une question occupe déjà la position " + request.position());
        }
        Question question = buildQuestion(request);
        quiz.addQuestion(question);
        quizRepository.save(quiz);
        return toView(quiz, true);
    }

    @Transactional
    public QuizViewDto updateQuestion(Long questionId, QuestionRequest request) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("Question introuvable"));
        Quiz quiz = requireOwned(question.getQuiz().getId());
        validateOptions(request);

        question.setStatement(request.statement().trim());
        question.setType(request.type());
        question.setPoints(request.points() != null ? request.points() : 1);
        question.setPosition(request.position());
        question.getOptions().clear();
        for (OptionRequest option : request.options()) {
            question.addOption(buildOption(option));
        }
        questionRepository.save(question);
        return toView(quiz, true);
    }

    @Transactional
    public void deleteQuestion(Long questionId) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("Question introuvable"));
        requireOwned(question.getQuiz().getId());
        questionRepository.delete(question);
    }

    // ---------- lecture ----------

    @Transactional(readOnly = true)
    public Quiz requireOwned(Long quizId) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz introuvable"));
        courseService.requireOwned(quiz.getCourseId());
        return quiz;
    }

    @Transactional(readOnly = true)
    public Quiz requireQuiz(Long quizId) {
        return quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz introuvable"));
    }

    /** Liste des quiz d'un cours (contrôles + examen final) pour l'apprenant inscrit ou le propriétaire. */
    @Transactional(readOnly = true)
    public com.educa.backend.quiz.dto.CourseQuizzesDto listForCourse(Long courseId) {
        return listForCourse(courseId, null);
    }

    /** Idem ; titres des quiz traduits dans {@code lang} pour l'apprenant. */
    @Transactional(readOnly = true)
    public com.educa.backend.quiz.dto.CourseQuizzesDto listForCourse(Long courseId, String lang) {
        boolean owner = courseService.isOwnerOrAdmin(courseId);
        if (!owner) {
            enrollmentService.requireCourseAccess(CurrentUser.id(), courseId);
        }
        com.educa.backend.quiz.dto.CourseQuizzesDto list = listRefs(courseId);
        String source = owner ? null : sourceLanguage(courseId, lang);
        if (source == null) {
            return list;
        }
        List<com.educa.backend.quiz.dto.CourseQuizzesDto.QuizRefDto> all = new java.util.ArrayList<>(list.controls());
        all.addAll(list.lessonTests());
        if (list.finalExam() != null) all.add(list.finalExam());
        var found = translations.localize(lang, all.stream().map(r -> new TranslationService.Item(QUIZ, r.quizId(), source,
                java.util.Map.of("title", r.title()))).toList());
        java.util.function.UnaryOperator<com.educa.backend.quiz.dto.CourseQuizzesDto.QuizRefDto> tr = r -> r == null ? null
                : new com.educa.backend.quiz.dto.CourseQuizzesDto.QuizRefDto(r.quizId(), r.chapterId(), r.contentId(),
                        r.type(), TranslationService.pick(found, QUIZ, r.quizId(), "title", r.title()), r.questionCount(),
                        r.maxAttempts(), r.passThreshold());
        return new com.educa.backend.quiz.dto.CourseQuizzesDto(list.controls().stream().map(tr).toList(),
                list.lessonTests().stream().map(tr).toList(), tr.apply(list.finalExam()));
    }

    private static final String QUIZ = "QUIZ";
    private static final String QUESTION = "QUESTION";
    private static final String OPTION = "OPTION";

    /** Langue d'origine du cours, ou {@code null} s'il n'y a rien à traduire (pas de langue, cours non publié). */
    private String sourceLanguage(Long courseId, String lang) {
        if (lang == null || lang.isBlank()) {
            return null;
        }
        var course = courseService.requireCourse(courseId);
        return course.isPublished() ? course.getLanguage() : null;
    }

    private QuizViewDto localize(QuizViewDto view, Long courseId, String lang) {
        String source = sourceLanguage(courseId, lang);
        if (source == null) {
            return view;
        }
        var found = translations.localize(lang, items(view, source));
        List<QuestionViewDto> questions = view.questions().stream().map(q -> new QuestionViewDto(q.id(),
                TranslationService.pick(found, QUESTION, q.id(), "statement", q.statement()), q.type(), q.points(),
                q.position(), q.options().stream().map(o -> new OptionViewDto(o.id(),
                        TranslationService.pick(found, OPTION, o.id(), "label", o.label()), o.position(), o.correct()))
                        .toList())).toList();
        return new QuizViewDto(view.id(), view.type(), TranslationService.pick(found, QUIZ, view.id(), "title",
                view.title()), view.passThreshold(), view.maxAttempts(), view.answersVisible(), questions);
    }

    private static List<TranslationService.Item> items(QuizViewDto view, String source) {
        List<TranslationService.Item> items = new java.util.ArrayList<>();
        items.add(new TranslationService.Item(QUIZ, view.id(), source, java.util.Map.of("title", view.title())));
        for (QuestionViewDto q : view.questions()) {
            items.add(new TranslationService.Item(QUESTION, q.id(), source, java.util.Map.of("statement", q.statement())));
            for (OptionViewDto o : q.options()) {
                items.add(new TranslationService.Item(OPTION, o.id(), source, java.util.Map.of("label", o.label())));
            }
        }
        return items;
    }

    /** Fait traduire d'avance, dans toutes les langues, les quiz des cours publiés ; renvoie le nombre de quiz. */
    @Transactional(readOnly = true)
    public int prefillTranslations() {
        int count = 0;
        for (Quiz quiz : quizRepository.findAll()) {
            var course = courseService.requireCourse(quiz.getCourseId());
            if (course.isPublished() && !course.isDeleted()) {
                translations.prefill(items(toView(quiz, false), course.getLanguage()));
                count++;
            }
        }
        return count;
    }

    private com.educa.backend.quiz.dto.CourseQuizzesDto listRefs(Long courseId) {
        var controls = quizRepository.findByCourseIdAndTypeOrderByIdAsc(courseId, QuizType.CONTROL).stream()
                .map(this::toRef)
                .toList();
        var lessonTests = quizRepository.findByCourseIdAndTypeOrderByIdAsc(courseId, QuizType.LESSON_TEST).stream()
                .map(this::toRef)
                .toList();
        var finalExam = quizRepository.findByCourseIdAndType(courseId, QuizType.FINAL_EXAM)
                .map(this::toRef)
                .orElse(null);
        return new com.educa.backend.quiz.dto.CourseQuizzesDto(controls, lessonTests, finalExam);
    }

    private com.educa.backend.quiz.dto.CourseQuizzesDto.QuizRefDto toRef(Quiz quiz) {
        return new com.educa.backend.quiz.dto.CourseQuizzesDto.QuizRefDto(quiz.getId(), quiz.getChapterId(),
                quiz.getContentId(), quiz.getType().name(), quiz.getTitle(), quiz.getQuestions().size(),
                quiz.getMaxAttempts(), quiz.getPassThreshold());
    }

    public QuizViewDto toView(Quiz quiz, boolean answersVisible) {
        List<QuestionViewDto> questions = quiz.getQuestions().stream()
                .map(q -> new QuestionViewDto(q.getId(), q.getStatement(), q.getType().name(), q.getPoints(),
                        q.getPosition(),
                        q.getOptions().stream()
                                .map(o -> new OptionViewDto(o.getId(), o.getLabel(), o.getPosition(),
                                        answersVisible ? o.isCorrect() : null))
                                .toList()))
                .toList();
        return new QuizViewDto(quiz.getId(), quiz.getType().name(), quiz.getTitle(), quiz.getPassThreshold(),
                quiz.getMaxAttempts(), answersVisible, questions);
    }

    // ---------- privé ----------

    private void validateOptions(QuestionRequest request) {
        List<OptionRequest> options = request.options();
        long correct = options.stream().filter(OptionRequest::correct).count();
        if (options.size() < 2) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Au moins 2 options sont requises");
        }
        if (correct < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Au moins une option correcte est requise");
        }
        if (request.type() == QuestionType.TRUE_FALSE && options.size() != 2) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Une question Vrai/Faux doit avoir exactement 2 options");
        }
        if (request.type() == QuestionType.SINGLE_CHOICE && correct != 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Une question à choix unique doit avoir exactement 1 réponse");
        }
    }

    private Question buildQuestion(QuestionRequest request) {
        Question question = new Question();
        question.setStatement(request.statement().trim());
        question.setType(request.type());
        question.setPoints(request.points() != null ? request.points() : 1);
        question.setPosition(request.position());
        for (OptionRequest option : request.options()) {
            question.addOption(buildOption(option));
        }
        return question;
    }

    private AnswerOption buildOption(OptionRequest request) {
        AnswerOption option = new AnswerOption();
        option.setLabel(request.label().trim());
        option.setCorrect(request.correct());
        option.setPosition(request.position());
        return option;
    }
}
