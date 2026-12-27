package com.educa.backend.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

import org.springframework.core.io.ClassPathResource;

import com.educa.backend.course.CourseCategory;
import com.educa.backend.course.CourseLevel;

import tools.jackson.databind.json.JsonMapper;

/**
 * Catalogue de démonstration, lu dans {@code resources/demo/courses.json}. Chaque cours a une photo de
 * couverture {@code resources/demo/covers/<slug>.jpg} (crédits : {@code demo/covers/CREDITS.md}).
 */
final class DemoCatalog {

    private DemoCatalog() {
    }

    /** {@code owner} : clé du formateur ; {@code promo} : prix promotionnel, ou {@code null}. */
    record CourseSpec(String slug, String title, String subtitle, String description, String owner,
                      CourseCategory category, CourseLevel level, String hours, String price, String promo,
                      List<String> objectives, List<String> prerequisites, String audience,
                      List<ChapterSpec> chapters, List<QuestionSpec> exam, List<ReviewSpec> reviews) {
    }

    /** {@code lessons} : paires [titre, texte]. */
    record ChapterSpec(String title, List<List<String>> lessons, List<QuestionSpec> quiz) {
    }

    /** Vrai/faux si {@code tf} est renseigné, sinon choix parmi {@code ok} (justes) et {@code ko} (fausses). */
    record QuestionSpec(String q, Boolean tf, List<String> ok, List<String> ko) {
    }

    /** Avis d'un apprenant de démo ({@code by} : partie locale de son email), commentaire facultatif. */
    record ReviewSpec(String by, int stars, String text) {
    }

    /**
     * Enrichissement d'une leçon de démo (chapitre et leçon numérotés à partir de 1) : photo (couverture du cours)
     * si {@code caption}, exercice corrigé si {@code exercise}, test de leçon si {@code test} — chacun facultatif.
     */
    record LessonExtraSpec(String slug, int chapter, int lesson, String caption, String exercise, String solution,
                           List<QuestionSpec> test) {
    }

    static List<LessonExtraSpec> lessonExtras() {
        try (InputStream in = new ClassPathResource("demo/lesson-extras.json").getInputStream()) {
            return List.of(JsonMapper.shared().readValue(in, LessonExtraSpec[].class));
        } catch (IOException e) {
            throw new UncheckedIOException("Enrichissements de démo illisibles", e);
        }
    }

    static List<CourseSpec> load() {
        try (InputStream in = new ClassPathResource("demo/courses.json").getInputStream()) {
            return List.of(JsonMapper.shared().readValue(in, CourseSpec[].class));
        } catch (IOException e) {
            throw new UncheckedIOException("Catalogue de démo illisible", e);
        }
    }

    static byte[] cover(String slug) {
        try (InputStream in = new ClassPathResource("demo/covers/" + slug + ".jpg").getInputStream()) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Couverture de démo illisible : " + slug, e);
        }
    }
}
