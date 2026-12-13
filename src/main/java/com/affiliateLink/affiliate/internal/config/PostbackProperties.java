package com.affiliateLink.affiliate.internal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

//Propriétés « affiliate.postback.* » de application.yml.

@Validated // l'application refuse de démarrer avec une limite absente, nulle ou absurde.
@ConfigurationProperties(prefix = "affiliate.postback")
public record PostbackProperties(
        @Min(1) @Max(100_000) int rateLimitPerMinute) {   // déclarations par minute et par advertiser
}