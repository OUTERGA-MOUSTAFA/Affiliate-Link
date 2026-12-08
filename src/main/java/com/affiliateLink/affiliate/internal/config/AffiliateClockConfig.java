package com.affiliateLink.affiliate.internal.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Horloge injectable : la date des clics est contrôlable dans les tests. */
@Configuration
class AffiliateClockConfig {

    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }
}