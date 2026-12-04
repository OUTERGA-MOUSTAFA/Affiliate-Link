package com.affiliateLink.profile.internal.dto;

import jakarta.validation.constraints.NotBlank;

/** Corps de POST /api/auth/refresh et /api/auth/logout. */
public record RefreshRequest(@NotBlank String refreshToken) {

    // Le toString() automatique d'un record afficherait le token
    @Override
    public String toString() {
        return "RefreshRequest[refreshToken=***]";
    }
}
