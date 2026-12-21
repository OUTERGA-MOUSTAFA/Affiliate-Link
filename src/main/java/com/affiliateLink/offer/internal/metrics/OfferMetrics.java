package com.affiliateLink.offer.internal.metrics;

import org.springframework.stereotype.Component;

import com.affiliateLink.offer.CampagneMiseEnPause.Motif;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

@Component
public class OfferMetrics {

    private final MeterRegistry registry;

    public OfferMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /** Seules deux causes sont comptées ; une pause manuelle ou un remplacement ne l'est pas. */
    public void pause(Motif motif) {
        String cause = switch (motif) {
            case BUDGET_EPUISE -> "budget_epuise";
            case SUSPENSION_ADVERTISER -> "advertiser_suspendu";
            default -> null;
        };
        if (cause != null) {
            Counter.builder("affiliate.campagnes.pauses")
                    .description("Campagnes mises en pause automatiquement")
                    .tag("cause", cause)
                    .register(registry)
                    .increment();
        }
    }
}