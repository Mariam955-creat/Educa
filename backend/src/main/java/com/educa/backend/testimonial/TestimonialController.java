package com.educa.backend.testimonial;

import org.springframework.data.domain.PageRequest;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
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

import com.educa.backend.common.web.PageResponse;
import com.educa.backend.security.CurrentUser;
import com.educa.backend.testimonial.dto.MyTestimonialDto;
import com.educa.backend.testimonial.dto.TestimonialDto;
import com.educa.backend.testimonial.dto.TestimonialRequest;
import com.educa.backend.testimonial.dto.TestimonialSummaryDto;

import jakarta.validation.Valid;

/** Témoignages publiés (public) et « Mon témoignage » (compte connecté). */
@RestController
@RequestMapping("/api/v1")
public class TestimonialController {

    private final TestimonialService service;

    public TestimonialController(TestimonialService service) {
        this.service = service;
    }

    @GetMapping("/testimonials")
    public PageResponse<TestimonialDto> published(@RequestParam(required = false) TestimonialAudience audience,
            @RequestParam(defaultValue = "false") boolean featured, @RequestParam(defaultValue = "fr") String lang,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return PageResponse.of(service.published(audience, featured, lang,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50))));
    }

    @GetMapping("/testimonials/summary")
    public TestimonialSummaryDto summary() {
        return service.summary();
    }

    @GetMapping("/me/testimonial")
    @PreAuthorize("isAuthenticated()")
    public MyTestimonialDto mine() {
        return service.mine(CurrentUser.id());
    }

    @PutMapping("/me/testimonial")
    @PreAuthorize("isAuthenticated()")
    public MyTestimonialDto save(@Valid @RequestBody TestimonialRequest request) {
        return service.save(CurrentUser.id(), request);
    }

    @DeleteMapping("/me/testimonial")
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete() {
        service.delete(CurrentUser.id());
    }

    @PostMapping(path = "/me/testimonial/video", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    public MyTestimonialDto uploadVideo(@RequestParam("file") MultipartFile file) {
        return service.uploadVideo(CurrentUser.id(), file);
    }

    @DeleteMapping("/me/testimonial/video")
    @PreAuthorize("isAuthenticated()")
    public MyTestimonialDto removeVideo() {
        return service.removeVideo(CurrentUser.id());
    }

    /** Vidéo lue en ligne (pas en téléchargement) ; `nosniff` : le navigateur s'en tient au type détecté. */
    @GetMapping("/testimonials/{id}/video")
    public ResponseEntity<Resource> video(@PathVariable Long id) {
        TestimonialService.Video video = service.video(id, CurrentUser.optionalId(), CurrentUser.isAdmin());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(video.mimeType()))
                .cacheControl(CacheControl.noCache())
                .header("X-Content-Type-Options", "nosniff")
                .body(video.resource());
    }
}
