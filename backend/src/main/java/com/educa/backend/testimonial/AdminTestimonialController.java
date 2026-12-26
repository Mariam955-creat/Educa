package com.educa.backend.testimonial;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.educa.backend.common.web.PageResponse;
import com.educa.backend.security.CurrentUser;
import com.educa.backend.testimonial.dto.AdminTestimonialDto;
import com.educa.backend.testimonial.dto.RejectTestimonialRequest;
import com.educa.backend.testimonial.dto.UpdateTestimonialRequest;

import jakarta.validation.Valid;

/** Modération des témoignages : valider, refuser ou retirer (motif), mettre en avant, ordonner, supprimer. */
@RestController
@RequestMapping("/api/v1/admin/testimonials")
@PreAuthorize("hasRole('ADMIN')")
public class AdminTestimonialController {

    private final TestimonialService service;

    public AdminTestimonialController(TestimonialService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<AdminTestimonialDto> list(@RequestParam(required = false) TestimonialStatus status,
            @RequestParam(required = false) TestimonialAudience audience,
            @PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.of(service.adminList(status, audience, pageable));
    }

    @PostMapping("/{id}/approve")
    public AdminTestimonialDto approve(@PathVariable Long id) {
        return service.approve(id, CurrentUser.id());
    }

    @PostMapping("/{id}/reject")
    public AdminTestimonialDto reject(@PathVariable Long id, @Valid @RequestBody RejectTestimonialRequest request) {
        return service.reject(id, CurrentUser.id(), request.reason());
    }

    @PatchMapping("/{id}")
    public AdminTestimonialDto update(@PathVariable Long id, @Valid @RequestBody UpdateTestimonialRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.adminDelete(id);
    }
}
