package com.educa.backend.translation;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** État de la traduction automatique (administration) : activée, quota DeepL consommé, traductions gardées. */
@RestController
@RequestMapping("/api/v1/admin/translations")
@PreAuthorize("hasRole('ADMIN')")
public class AdminTranslationController {

    private final TranslationService translations;

    public AdminTranslationController(TranslationService translations) {
        this.translations = translations;
    }

    /**
     * @param characterCount caractères traduits ce mois-ci chez DeepL ({@code null} si inconnu)
     * @param stored         traductions gardées en base
     * @param pending        textes en cours de traduction
     */
    public record TranslationStatus(boolean enabled, Long characterCount, Long characterLimit, long stored,
            int pending) {
    }

    @GetMapping("/status")
    public TranslationStatus status() {
        var usage = translations.enabled() ? translations.usage().orElse(null) : null;
        return new TranslationStatus(translations.enabled(), usage != null ? usage.characterCount() : null,
                usage != null ? usage.characterLimit() : null, translations.stored(), translations.pending());
    }
}
