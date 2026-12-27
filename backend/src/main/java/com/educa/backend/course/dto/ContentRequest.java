package com.educa.backend.course.dto;

import com.educa.backend.course.ContentType;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Création ou modification d'une leçon. Tous les supports sont facultatifs : texte, exercice (consigne +
 * correction), légende de la photo ; vidéo, photo et document s'envoient à part (multipart). {@code type} est
 * facultatif (support principal annoncé, recalculé dès qu'un fichier est ajouté ou retiré).
 */
public record ContentRequest(
        ContentType type,
        @NotBlank @Size(max = 200) String title,
        @NotNull @Min(1) Integer position,
        @Size(max = 100_000) String textBody,
        @Size(max = 300) String imageCaption,
        @Size(max = 20_000) String exerciseBody,
        @Size(max = 20_000) String exerciseSolution) {
}
