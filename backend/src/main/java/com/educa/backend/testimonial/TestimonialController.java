package com.educa.backend.testimonial;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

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
    public Page<TestimonialDto> published(@RequestParam(required = false) TestimonialAudience audience,
            @RequestParam(defaultValue = "false") boolean featured, @RequestParam(defaultValue = "fr") String lang,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        return service.published(audience, featured, lang,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50)));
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
}
