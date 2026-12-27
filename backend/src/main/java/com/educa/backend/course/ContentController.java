package com.educa.backend.course;

import java.util.List;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.course.dto.ContentDto;
import com.educa.backend.course.dto.ContentRequest;
import com.educa.backend.enrollment.EnrollmentService;
import com.educa.backend.security.CurrentUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
public class ContentController {

    private final ContentService contentService;
    private final CourseService courseService;
    private final EnrollmentService enrollmentService;

    public ContentController(ContentService contentService, CourseService courseService,
                             EnrollmentService enrollmentService) {
        this.contentService = contentService;
        this.courseService = courseService;
        this.enrollmentService = enrollmentService;
    }

    @PostMapping("/chapters/{chapterId}/contents")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ContentDto create(@PathVariable Long chapterId, @Valid @RequestBody ContentRequest request) {
        return contentService.create(chapterId, request);
    }

    @PutMapping("/contents/{id}")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'ADMIN')")
    public ContentDto update(@PathVariable Long id, @Valid @RequestBody ContentRequest request) {
        return contentService.update(id, request);
    }

    @DeleteMapping("/contents/{id}")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        contentService.delete(id);
    }

    @PostMapping("/contents/{id}/file")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'ADMIN')")
    public ContentDto uploadFile(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return contentService.attachFile(id, file);
    }

    /** Route historique : le document de la leçon, ou à défaut sa vidéo. */
    @GetMapping("/contents/{id}/file")
    public ResponseEntity<Resource> downloadFile(@PathVariable Long id) {
        Content content = readable(id);
        return content.hasFile() || !content.hasVideo() ? serve(content, LessonFile.DOCUMENT) : serve(content, LessonFile.VIDEO);
    }

    // ---------- supports d'une leçon : vidéo, document, photo (chacun facultatif) ----------

    @PostMapping("/contents/{id}/video")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'ADMIN')")
    public ContentDto uploadVideo(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return contentService.attach(id, LessonFile.VIDEO, file);
    }

    @PostMapping("/contents/{id}/document")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'ADMIN')")
    public ContentDto uploadDocument(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return contentService.attach(id, LessonFile.DOCUMENT, file);
    }

    @PostMapping("/contents/{id}/image")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'ADMIN')")
    public ContentDto uploadImage(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return contentService.attach(id, LessonFile.IMAGE, file);
    }

    @DeleteMapping("/contents/{id}/video")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'ADMIN')")
    public ContentDto removeVideo(@PathVariable Long id) {
        return contentService.detach(id, LessonFile.VIDEO);
    }

    @DeleteMapping("/contents/{id}/document")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'ADMIN')")
    public ContentDto removeDocument(@PathVariable Long id) {
        return contentService.detach(id, LessonFile.DOCUMENT);
    }

    @DeleteMapping("/contents/{id}/image")
    @PreAuthorize("hasAnyRole('INSTRUCTOR', 'ADMIN')")
    public ContentDto removeImage(@PathVariable Long id) {
        return contentService.detach(id, LessonFile.IMAGE);
    }

    @GetMapping("/contents/{id}/video")
    public ResponseEntity<Resource> video(@PathVariable Long id) {
        return serve(readable(id), LessonFile.VIDEO);
    }

    @GetMapping("/contents/{id}/document")
    public ResponseEntity<Resource> document(@PathVariable Long id) {
        return serve(readable(id), LessonFile.DOCUMENT);
    }

    @GetMapping("/contents/{id}/image")
    public ResponseEntity<Resource> image(@PathVariable Long id) {
        return serve(readable(id), LessonFile.IMAGE);
    }

    /** Leçon lisible par l'utilisateur courant : propriétaire, admin, ou inscrit au cours. */
    private Content readable(Long id) {
        Content content = contentService.requireForReading(id);
        Long courseId = contentService.courseIdOf(id);
        if (!courseService.isOwnerOrAdmin(courseId)) {
            enrollmentService.requireCourseAccess(CurrentUser.id(), courseId);
        }
        return content;
    }

    private ResponseEntity<Resource> serve(Content content, LessonFile slot) {
        String key = switch (slot) {
            case VIDEO -> content.getVideoKey();
            case DOCUMENT -> content.getFileKey();
            case IMAGE -> content.getImageKey();
        };
        if (key == null || key.isBlank()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Aucun fichier associé à ce contenu");
        }
        String mime = switch (slot) {
            case VIDEO -> content.getVideoType();
            case DOCUMENT -> content.getMimeType();
            case IMAGE -> content.getImageType();
        };
        String name = switch (slot) {
            case VIDEO -> content.getVideoName();
            case DOCUMENT -> content.getFileName();
            case IMAGE -> "photo";
        };
        // Type détecté au téléversement, parsé défensivement ; seuls les formats sûrs sont servis « inline »
        // (les autres en pièce jointe) pour qu'un HTML/SVG piégé ne s'exécute pas sur l'origine de l'API.
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        if (mime != null) {
            try {
                mediaType = MediaType.parseMediaType(mime);
            } catch (InvalidMediaTypeException ignored) {
                // reste application/octet-stream
            }
        }
        String disposition = (isInlineSafe(mediaType) ? "inline" : "attachment")
                + "; filename=\"" + sanitizeFilename(name) + "\"";
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .header("X-Content-Type-Options", "nosniff")
                .body(contentService.load(key));
    }

    private static final List<MediaType> INLINE_SAFE = List.of(
            MediaType.APPLICATION_PDF,
            new MediaType("image"),
            new MediaType("video"),
            new MediaType("audio"));

    private static boolean isInlineSafe(MediaType type) {
        if (MediaType.valueOf("image/svg+xml").isCompatibleWith(type)) {
            return false; // un SVG peut embarquer du script
        }
        return INLINE_SAFE.stream().anyMatch(safe -> safe.isCompatibleWith(type));
    }

    private static String sanitizeFilename(String name) {
        if (name == null || name.isBlank()) {
            return "fichier";
        }
        String cleaned = name.replaceAll("[\\r\\n\"\\\\/]", "_").trim();
        return cleaned.isBlank() ? "fichier" : cleaned;
    }
}
