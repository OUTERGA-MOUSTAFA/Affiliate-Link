package com.affiliateLink.profile.internal.security;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Propriétés "jwt.*" de application.yml.
 * @Validated : l'application refuse de démarrer si le secret est absent.
 */
@Validated 
@ConfigurationProperties (prefix = "jwt")
record JwtProperties(
        @NotBlank String secret,              // clé HMAC encodée en base64
        @NotNull @DurationMin(seconds = 1) Duration accessExpiration,
        @NotNull @DurationMin(seconds = 1) Duration refreshExpiration) {
}