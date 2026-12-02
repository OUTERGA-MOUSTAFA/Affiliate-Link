package com.affiliateLink.profile.internal.dto;

import java.time.Duration;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn) { // durée de vie de l'access token, en secondes

    public static AuthResponse bearer(String accessToken, String refreshToken, Duration accessExpiration) {
        return new AuthResponse(accessToken, refreshToken, "Bearer", accessExpiration.toSeconds());
    }

    @Override
    public String toString() {
        return "AuthResponse[tokenType=" + tokenType + ", expiresIn=" + expiresIn + "]"; // jamais les tokens
    }
}