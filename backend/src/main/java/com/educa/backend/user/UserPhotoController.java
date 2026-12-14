package com.educa.backend.user;

import java.time.Duration;

import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.educa.backend.security.CurrentUser;
import com.educa.backend.user.dto.UserDto;

@RestController
@RequestMapping("/api/v1")
public class UserPhotoController {

    private final UserPhotoService photoService;

    public UserPhotoController(UserPhotoService photoService) {
        this.photoService = photoService;
    }

    @PostMapping("/auth/me/photo")
    public UserDto upload(@RequestParam("file") MultipartFile file) {
        return photoService.upload(CurrentUser.id(), file);
    }

    @DeleteMapping("/auth/me/photo")
    public UserDto remove() {
        return photoService.remove(CurrentUser.id());
    }

    /** Public ; l'adresse contient un identifiant aléatoire et change à chaque nouvelle photo. */
    @GetMapping("/avatars/{fileName}")
    public ResponseEntity<Resource> download(@PathVariable String fileName) {
        UserPhotoService.Photo photo = photoService.loadPhoto(fileName);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.mimeType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.resource());
    }
}
