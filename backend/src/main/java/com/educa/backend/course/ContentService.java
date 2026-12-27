package com.educa.backend.course;

import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.config.EducaProperties;
import com.educa.backend.course.dto.ContentDto;
import com.educa.backend.course.dto.ContentRequest;
import com.educa.backend.storage.FileTypeDetector;
import com.educa.backend.storage.StorageService;

@Service
public class ContentService {

    /** Types MIME acceptés pour un contenu VIDEO. */
    private static final Set<String> VIDEO_MIME_TYPES = Set.of(
            "video/mp4", "video/webm", "video/ogg", "video/quicktime");

    /** Types MIME acceptés pour un contenu DOCUMENT (documents bureautiques, PDF, images, archives). */
    private static final Set<String> DOCUMENT_MIME_TYPES = Set.of(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "text/plain", "text/csv", "text/markdown",
            "image/png", "image/jpeg", "image/gif", "image/webp",
            "application/zip");

    /** Photos d'une leçon : affichées dans la page, donc formats d'image courants seulement. */
    private static final Set<String> IMAGE_MIME_TYPES = Set.of("image/png", "image/jpeg", "image/webp", "image/gif");

    /** Taille maximale d'une photo. */
    private static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;

    private final ContentRepository contentRepository;
    private final ChapterService chapterService;
    private final CourseMapper mapper;
    private final StorageService storageService;
    private final FileTypeDetector fileTypeDetector;
    private final EducaProperties properties;

    public ContentService(ContentRepository contentRepository, ChapterService chapterService,
                          CourseMapper mapper, StorageService storageService, FileTypeDetector fileTypeDetector,
                          EducaProperties properties) {
        this.contentRepository = contentRepository;
        this.chapterService = chapterService;
        this.mapper = mapper;
        this.storageService = storageService;
        this.fileTypeDetector = fileTypeDetector;
        this.properties = properties;
    }

    @Transactional
    public ContentDto create(Long chapterId, ContentRequest request) {
        Chapter chapter = chapterService.requireOwned(chapterId);
        if (contentRepository.existsByChapterIdAndPosition(chapterId, request.position())) {
            throw new ApiException(HttpStatus.CONFLICT, "Un contenu occupe déjà la position " + request.position());
        }
        Content content = new Content();
        apply(content, request);
        chapter.addContent(content);
        return mapper.toContentDto(contentRepository.save(content));
    }

    @Transactional
    public ContentDto update(Long contentId, ContentRequest request) {
        Content content = requireOwned(contentId);
        if (request.position() != content.getPosition()
                && contentRepository.existsByChapterIdAndPosition(content.getChapter().getId(), request.position())) {
            throw new ApiException(HttpStatus.CONFLICT, "Un contenu occupe déjà la position " + request.position());
        }
        apply(content, request);
        return mapper.toContentDto(content);
    }

    @Transactional
    public void delete(Long contentId) {
        Content content = requireOwned(contentId);
        for (String key : new String[] { content.getFileKey(), content.getVideoKey(), content.getImageKey() }) {
            if (key != null) {
                storageService.delete(key);
            }
        }
        contentRepository.delete(content);
    }

    /**
     * Route historique {@code POST /contents/{id}/file} : le fichier va dans l'emplacement du support principal
     * annoncé (vidéo pour une leçon VIDEO, document sinon). Une leçon TEXT ne reçoit pas de fichier par cette route.
     */
    @Transactional
    public ContentDto attachFile(Long contentId, MultipartFile file) {
        Content content = requireOwned(contentId);
        if (content.getType() == ContentType.TEXT) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Un contenu TEXT ne porte pas de fichier");
        }
        return attach(contentId, content.getType() == ContentType.VIDEO ? LessonFile.VIDEO : LessonFile.DOCUMENT, file);
    }

    /** Ajoute ou remplace la vidéo, le document ou la photo d'une leçon (type réel vérifié). */
    @Transactional
    public ContentDto attach(Long contentId, LessonFile slot, MultipartFile file) {
        Content content = requireOwned(contentId);
        String detected = validateUpload(file, slot);
        String key = storageService.store(file, "contents/" + contentId);
        String name = StringUtils.getFilename(file.getOriginalFilename());
        String previous = switch (slot) {
            case VIDEO -> {
                String old = content.getVideoKey();
                content.setVideoKey(key);
                content.setVideoName(name);
                content.setVideoType(detected);
                yield old;
            }
            case DOCUMENT -> {
                String old = content.getFileKey();
                content.setFileKey(key);
                content.setFileName(name);
                content.setMimeType(detected);
                yield old;
            }
            case IMAGE -> {
                String old = content.getImageKey();
                content.setImageKey(key);
                content.setImageType(detected);
                yield old;
            }
        };
        if (previous != null) {
            storageService.delete(previous);
        }
        content.refreshType();
        return mapper.toContentDto(content);
    }

    /** Retire la vidéo, le document ou la photo d'une leçon. */
    @Transactional
    public ContentDto detach(Long contentId, LessonFile slot) {
        Content content = requireOwned(contentId);
        String key = switch (slot) {
            case VIDEO -> content.getVideoKey();
            case DOCUMENT -> content.getFileKey();
            case IMAGE -> content.getImageKey();
        };
        if (key != null) {
            storageService.delete(key);
        }
        switch (slot) {
            case VIDEO -> {
                content.setVideoKey(null);
                content.setVideoName(null);
                content.setVideoType(null);
            }
            case DOCUMENT -> {
                content.setFileKey(null);
                content.setFileName(null);
                content.setMimeType(null);
            }
            case IMAGE -> {
                content.setImageKey(null);
                content.setImageType(null);
            }
        }
        content.refreshType();
        return mapper.toContentDto(content);
    }

    @Transactional(readOnly = true)
    public Content requireOwned(Long contentId) {
        Content content = contentRepository.findById(contentId)
                .orElseThrow(() -> new ResourceNotFoundException("Contenu introuvable"));
        chapterService.requireOwned(content.getChapter().getId());
        return content;
    }

    @Transactional(readOnly = true)
    public Content requireForReading(Long contentId) {
        return contentRepository.findById(contentId)
                .orElseThrow(() -> new ResourceNotFoundException("Contenu introuvable"));
    }

    @Transactional(readOnly = true)
    public Long courseIdOf(Long contentId) {
        return contentRepository.findCourseId(contentId)
                .orElseThrow(() -> new ResourceNotFoundException("Contenu introuvable"));
    }

    public org.springframework.core.io.Resource loadFile(Content content) {
        return storageService.loadAsResource(content.getFileKey());
    }

    public org.springframework.core.io.Resource load(String key) {
        return storageService.loadAsResource(key);
    }

    /**
     * Contrôle la taille et le type réel du fichier téléversé avant écriture sur le stockage.
     * Le type est détecté à partir du contenu (magic bytes, {@link FileTypeDetector}) — jamais du
     * {@code Content-Type} déclaré par le client, trivialement falsifiable.
     *
     * @return le type MIME détecté
     */
    private String validateUpload(MultipartFile file, LessonFile slot) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Fichier vide");
        }
        long maxBytes = (long) properties.storage().maxFileSizeMb() * 1024 * 1024;
        if (file.getSize() > maxBytes) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "Fichier trop volumineux (max " + properties.storage().maxFileSizeMb() + " Mo)");
        }
        if (slot == LessonFile.IMAGE && file.getSize() > MAX_IMAGE_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Photo trop volumineuse (max 5 Mo)");
        }
        String detected = fileTypeDetector.detect(file);
        Set<String> allowed = switch (slot) {
            case VIDEO -> VIDEO_MIME_TYPES;
            case DOCUMENT -> DOCUMENT_MIME_TYPES;
            case IMAGE -> IMAGE_MIME_TYPES;
        };
        if (!allowed.contains(detected)) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "Type de fichier non autorisé : " + detected);
        }
        return detected;
    }

    /** Les supports texte sont tous facultatifs : un champ vide retire le support. */
    private void apply(Content content, ContentRequest request) {
        content.setTitle(request.title().trim());
        content.setPosition(request.position());
        content.setTextBody(blankToNull(request.textBody()));
        content.setImageCaption(blankToNull(request.imageCaption()));
        content.setExerciseBody(blankToNull(request.exerciseBody()));
        content.setExerciseSolution(blankToNull(request.exerciseSolution()));
        if (content.hasVideo() || content.hasFile()) {
            content.refreshType();
        } else {
            content.setType(request.type() != null ? request.type() : ContentType.TEXT);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
