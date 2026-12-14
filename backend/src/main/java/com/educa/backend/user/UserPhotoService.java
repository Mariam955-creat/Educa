package com.educa.backend.user;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.educa.backend.common.error.ApiException;
import com.educa.backend.common.error.ResourceNotFoundException;
import com.educa.backend.storage.FileTypeDetector;
import com.educa.backend.storage.StorageService;
import com.educa.backend.user.dto.UserDto;

/**
 * Photo de profil. Elle est servie sans jeton (une balise {@code <img>} n'en envoie pas) à une adresse
 * impossible à deviner, qui change à chaque nouvelle photo.
 */
@Service
public class UserPhotoService {

    private static final String FOLDER = "avatars";
    private static final long MAX_BYTES = 5L * 1024 * 1024;

    /** Formats acceptés et extension de stockage — pas de SVG, qui peut embarquer du script. */
    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/png", "png", "image/jpeg", "jpg", "image/webp", "webp", "image/gif", "gif");

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final StorageService storageService;
    private final FileTypeDetector fileTypeDetector;

    public UserPhotoService(UserRepository userRepository, UserMapper userMapper, StorageService storageService,
                            FileTypeDetector fileTypeDetector) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.storageService = storageService;
        this.fileTypeDetector = fileTypeDetector;
    }

    @Transactional
    public UserDto upload(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Fichier vide");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "Photo trop volumineuse (5 Mo maximum)");
        }
        // Type réel du contenu, jamais celui déclaré par le client
        String type = fileTypeDetector.detect(file);
        String extension = EXTENSIONS.get(type);
        if (extension == null) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Photo non autorisée (PNG, JPEG, WEBP ou GIF)");
        }
        User user = load(userId);
        String previous = user.getPhotoKey();
        user.setPhotoKey(storageService.store(bytes(file), FOLDER, extension));
        user.setPhotoType(type);
        userRepository.saveAndFlush(user);
        if (previous != null) {
            storageService.delete(previous);
        }
        return userMapper.toDto(user);
    }

    @Transactional
    public UserDto remove(Long userId) {
        User user = load(userId);
        String previous = user.getPhotoKey();
        if (previous != null) {
            user.setPhotoKey(null);
            user.setPhotoType(null);
            userRepository.saveAndFlush(user);
            storageService.delete(previous);
        }
        return userMapper.toDto(user);
    }

    @Transactional(readOnly = true)
    public Photo loadPhoto(String fileName) {
        User user = userRepository.findByPhotoKeyAndDeletedAtIsNull(FOLDER + "/" + fileName)
                .orElseThrow(() -> new ResourceNotFoundException("Photo introuvable"));
        return new Photo(storageService.loadAsResource(user.getPhotoKey()), user.getPhotoType());
    }

    /** URL publique de la photo, {@code null} si aucune ou si le compte est fermé. */
    static String photoUrl(User user) {
        return user == null || user.getPhotoKey() == null || user.getDeletedAt() != null ? null : "/api/v1/" + user.getPhotoKey();
    }

    private User load(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable"));
    }

    private static byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Lecture du fichier impossible", e);
        }
    }

    public record Photo(Resource resource, String mimeType) {
    }
}
