package com.affiliateLink.affiliate.internal.config;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Règles métier du module affiliate (affiliate.* dans application.yml), modifiables sans recompiler :
 * chaque valeur peut venir d'une variable d'environnement (AFFILIATE_ATTRIBUTION_WINDOW=45d).
 * Validées au démarrage : une valeur absente ou absurde empêche l'application de démarrer.
 */
@Validated
@ConfigurationProperties(prefix = "affiliate")
public record AffiliateProperties(
        @NotBlank String ipSecret,                                        // clé HMAC des IP (base64)
        @NotNull @DurationMin(minutes = 1) Duration billableClickWindow,  // un clic facturable par visiteur et par fenêtre
        @NotNull @DurationMin(days = 1) Duration attributionWindow) {    // âge maximal d'un clic déclaré

    /** Jamais le secret dans un log ni dans une exception. */
    @Override
    public String toString() {
        return "AffiliateProperties[ipSecret=****, billableClickWindow=" + billableClickWindow
                + ", attributionWindow=" + attributionWindow + "]";
    }
}