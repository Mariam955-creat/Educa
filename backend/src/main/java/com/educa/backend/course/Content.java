package com.educa.backend.course;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "contents")
@Getter
@Setter
@NoArgsConstructor
public class Content {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "chapter_id", nullable = false)
    private Chapter chapter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private ContentType type;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false)
    private int position;

    @Column(name = "text_body", columnDefinition = "text")
    private String textBody;

    @Column(name = "file_key", length = 500)
    private String fileKey;

    @Column(name = "file_name")
    private String fileName;

    @Column(name = "mime_type", length = 100)
    private String mimeType;

    // Supports facultatifs de la leçon (V34) : le formateur met ceux qu'il veut ; file_* = document

    @Column(name = "video_key", length = 500)
    private String videoKey;

    @Column(name = "video_name")
    private String videoName;

    @Column(name = "video_type", length = 100)
    private String videoType;

    @Column(name = "image_key", length = 500)
    private String imageKey;

    @Column(name = "image_type", length = 100)
    private String imageType;

    @Column(name = "image_caption", length = 300)
    private String imageCaption;

    @Column(name = "exercise_body", columnDefinition = "text")
    private String exerciseBody;

    @Column(name = "exercise_solution", columnDefinition = "text")
    private String exerciseSolution;

    /** Document joint à la leçon (emplacement historique {@code file_*}). */
    public boolean hasFile() {
        return fileKey != null && !fileKey.isBlank();
    }

    public boolean hasVideo() {
        return videoKey != null && !videoKey.isBlank();
    }

    public boolean hasImage() {
        return imageKey != null && !imageKey.isBlank();
    }

    /** Support principal, affiché dans les listes : vidéo, sinon document, sinon texte. */
    public void refreshType() {
        type = hasVideo() ? ContentType.VIDEO : hasFile() ? ContentType.DOCUMENT : ContentType.TEXT;
    }
}
