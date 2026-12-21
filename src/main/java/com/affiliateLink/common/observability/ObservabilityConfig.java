package com.affiliateLink.common.observability;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.observation.ServerRequestObservationContext;

import io.micrometer.observation.ObservationFilter;

/** Traces sans donnée personnelle : le chemin réel (avec le code d'affiliation) ne sort jamais. */
@Configuration
class ObservabilityConfig {

    @Bean
    ObservationFilter sansUrlComplete() {
        return context -> {
            if (context instanceof ServerRequestObservationContext) {
                context.removeHighCardinalityKeyValue("http.url");   // le template uri reste
            }
            return context;
        };
    }
}