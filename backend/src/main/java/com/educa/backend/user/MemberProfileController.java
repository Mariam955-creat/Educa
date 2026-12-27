package com.educa.backend.user;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.educa.backend.security.CurrentUser;
import com.educa.backend.user.dto.MemberProfileDto;

/** Profils publics des membres, réservés aux personnes connectées. */
@RestController
@RequestMapping("/api/v1/users")
public class MemberProfileController {

    private final UserService userService;

    public MemberProfileController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/{id}/profile")
    public MemberProfileDto profile(@PathVariable Long id,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String displayLanguage) {
        return userService.memberProfile(id, CurrentUser.id(), displayLanguage);
    }
}
