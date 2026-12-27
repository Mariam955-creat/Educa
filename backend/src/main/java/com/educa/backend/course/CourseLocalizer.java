package com.educa.backend.course;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.educa.backend.course.dto.ContentDto;
import com.educa.backend.translation.TranslationService;

/**
 * Traductions automatiques des cours publiés (fiche, chapitres, leçons) dans la langue de l'interface. Une traduction
 * saisie par le formateur (onglet « Traductions ») reste prioritaire : elle est appliquée avant par {@link CourseService}.
 */
@Component
class CourseLocalizer {

    static final String COURSE = "COURSE";
    static final String CHAPTER = "CHAPTER";
    static final String CONTENT = "CONTENT";

    private final TranslationService translations;

    CourseLocalizer(TranslationService translations) {
        this.translations = translations;
    }

    /** Fiches des cours (cartes du catalogue). */
    Localized cards(List<Course> courses, String lang) {
        if (lang == null || lang.isBlank()) {
            return Localized.NONE;
        }
        List<TranslationService.Item> items = courses.stream().filter(Course::isPublished).map(this::courseItem).toList();
        return new Localized(translations.localize(lang, items));
    }

    /** Page d'un cours : fiche, chapitres et, si visibles, leçons. */
    Localized detail(Course course, String lang, boolean withContents) {
        if (lang == null || lang.isBlank() || !course.isPublished()) {
            return Localized.NONE;
        }
        return new Localized(translations.localize(lang, items(course, withContents)));
    }

    /** Tout le contenu d'un cours publié, à traduire d'avance dans toutes les langues. */
    void prefill(Course course) {
        if (course.isPublished()) {
            translations.prefill(items(course, true));
        }
    }

    private List<TranslationService.Item> items(Course course, boolean withContents) {
        List<TranslationService.Item> items = new ArrayList<>();
        items.add(courseItem(course));
        for (Chapter chapter : course.getChapters()) {
            items.add(new TranslationService.Item(CHAPTER, chapter.getId(), course.getLanguage(),
                    fields("title", chapter.getTitle())));
            if (withContents) {
                for (Content content : chapter.getContents()) {
                    items.add(new TranslationService.Item(CONTENT, content.getId(), course.getLanguage(), fields(
                            "title", content.getTitle(), "textBody", content.getTextBody(),
                            "imageCaption", content.getImageCaption(), "exerciseBody", content.getExerciseBody(),
                            "exerciseSolution", content.getExerciseSolution())));
                }
            }
        }
        return items;
    }

    private TranslationService.Item courseItem(Course course) {
        return new TranslationService.Item(COURSE, course.getId(), course.getLanguage(), fields(
                "title", course.getTitle(), "subtitle", course.getSubtitle(), "description", course.getDescription(),
                "objectives", course.getObjectives(), "prerequisites", course.getPrerequisites(),
                "targetAudience", course.getTargetAudience()));
    }

    private static Map<String, String> fields(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            if (pairs[i + 1] != null && !pairs[i + 1].isBlank()) {
                map.put(pairs[i], pairs[i + 1]);
            }
        }
        return map;
    }

    /** Traductions trouvées ; {@link #get} rend l'original quand il n'y en a pas. */
    record Localized(Map<String, Map<Long, Map<String, String>>> values) {

        static final Localized NONE = new Localized(Map.of());

        String get(String type, Long id, String field, String original) {
            String value = values.getOrDefault(type, Map.of()).getOrDefault(id, Map.of()).get(field);
            return value != null ? value : original;
        }

        ContentDto content(ContentDto c) {
            return new ContentDto(c.id(), c.type(), get(CONTENT, c.id(), "title", c.title()), c.position(),
                    get(CONTENT, c.id(), "textBody", c.textBody()), c.fileName(), c.mimeType(), c.hasFile(),
                    c.hasVideo(), c.videoName(), c.hasImage(), get(CONTENT, c.id(), "imageCaption", c.imageCaption()),
                    get(CONTENT, c.id(), "exerciseBody", c.exerciseBody()),
                    get(CONTENT, c.id(), "exerciseSolution", c.exerciseSolution()));
        }
    }
}
