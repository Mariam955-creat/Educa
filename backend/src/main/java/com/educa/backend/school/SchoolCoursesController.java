package com.educa.backend.school;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.educa.backend.school.dto.SchoolCoursesDto;
import com.educa.backend.security.CurrentUser;

/** Cours inclus dans la licence de l'école de l'élève connecté, pour son niveau. */
@RestController
public class SchoolCoursesController {

    private final SchoolLicenseAccessProvider access;

    public SchoolCoursesController(SchoolLicenseAccessProvider access) {
        this.access = access;
    }

    @GetMapping("/api/v1/me/school-courses")
    @PreAuthorize("isAuthenticated()")
    public SchoolCoursesDto myCourses(@RequestParam(required = false) String displayLanguage) {
        return access.coursesFor(CurrentUser.id(), displayLanguage);
    }
}
