package com.affiliateLink.profile.internal.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.internal.dto.AuthResponse;
import com.affiliateLink.profile.internal.dto.LoginRequest;
import com.affiliateLink.profile.internal.dto.RefreshRequest;
import com.affiliateLink.profile.internal.security.AuthService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request); // 200 par défaut
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request,
            @AuthenticationPrincipal CurrentProfile current) {//AuthenticationPrincipal: Spring take principal in SecurityContext that JwtAuthenticationFilter put there
        authService.logout(request, current);
    }

    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutAll(@AuthenticationPrincipal CurrentProfile current) {
        authService.logoutAll(current);
    }
    
    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request); // 200, ou 401 via GlobalExceptionHandler
    }

}