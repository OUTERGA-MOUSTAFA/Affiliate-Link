package com.affiliateLink.profile.internal.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.internal.dto.StatusUpdateRequest;
import com.affiliateLink.profile.internal.service.AdminProfileService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin")
public class AdminProfileController {

    private final AdminProfileService adminProfileService;

    public AdminProfileController(AdminProfileService adminProfileService) {
        this.adminProfileService = adminProfileService;
    }

    @PatchMapping("/profiles/{id}/status")
    public ResponseEntity<Void> updateStatus(@PathVariable Long id,
            @Valid @RequestBody StatusUpdateRequest request,
            @AuthenticationPrincipal CurrentProfile current) {//@AuthenticationPrincipal kayjib principal li hte JwtAuthenticationFilter f SecurityContext
        adminProfileService.updateStatus(id, request.status(), current.id());
        return ResponseEntity.noContent().build();
    }
}