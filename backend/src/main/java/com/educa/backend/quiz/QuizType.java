package com.educa.backend.quiz;

public enum QuizType {
    /** Contrôle rattaché à un chapitre — tentatives illimitées. */
    CONTROL,
    /** Examen final rattaché au cours — tentatives limitées, déverrouillé à 100 % de progression. */
    FINAL_EXAM,
    /** Test d'une leçon (après la leçon) — tentatives illimitées ; doit être réussi pour débloquer l'examen final. */
    LESSON_TEST
}
