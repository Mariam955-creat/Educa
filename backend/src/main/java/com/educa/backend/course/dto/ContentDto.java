package com.educa.backend.course.dto;

import com.educa.backend.course.Content;
import com.educa.backend.course.ContentType;

/**
 * Leçon et ses supports facultatifs : seuls ceux que le formateur a ajoutés sont renseignés. {@code type} est le
 * support principal (vidéo, sinon document, sinon texte) ; {@code hasFile}, {@code fileName} et {@code mimeType}
 * désignent le document.
 */
public record ContentDto(
        Long id,
        ContentType type,
        String title,
        int position,
        String textBody,
        String fileName,
        String mimeType,
        boolean hasFile,
        boolean hasVideo,
        String videoName,
        boolean hasImage,
        String imageCaption,
        String exerciseBody,
        String exerciseSolution) {

    public static ContentDto of(Content c) {
        return new ContentDto(c.getId(), c.getType(), c.getTitle(), c.getPosition(), c.getTextBody(), c.getFileName(),
                c.getMimeType(), c.hasFile(), c.hasVideo(), c.getVideoName(), c.hasImage(), c.getImageCaption(),
                c.getExerciseBody(), c.getExerciseSolution());
    }
}
