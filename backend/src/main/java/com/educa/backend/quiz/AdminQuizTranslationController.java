package com.educa.backend.quiz;

import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Traduction d'avance des quiz des cours publiés (administration, DeepL en arrière-plan). */
@RestController
@RequestMapping("/api/v1/admin/quizzes")
@PreAuthorize("hasRole('ADMIN')")
public class AdminQuizTranslationController {

    private final QuizService quizService;

    public AdminQuizTranslationController(QuizService quizService) {
        this.quizService = quizService;
    }

    @PostMapping("/translate")
    public Map<String, Integer> translate() {
        return Map.of("quizzes", quizService.prefillTranslations());
    }
}
