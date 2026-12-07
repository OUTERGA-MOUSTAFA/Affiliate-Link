package com.affiliateLink.profile.internal.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.internal.dto.MeResponse;
import com.affiliateLink.profile.internal.service.ProfileService;

@RestController
@RequestMapping("/api/profiles")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    /** Profil de l'utilisateur connecté, résolu depuis le token : aucun id dans l'URL, donc pas d'IDOR. */
    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public MeResponse me(@AuthenticationPrincipal CurrentProfile current) {
        return profileService.me(current.id());
    }
}