package com.affiliateLink.offer.internal.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.offer.CampagneMiseEnPause;
import com.affiliateLink.offer.CampagneMiseEnPause.Motif;
import com.affiliateLink.offer.internal.entity.Campaign;
import com.affiliateLink.offer.internal.metrics.OfferMetrics;

/**
 * Seul point de sortie de l'état ACTIVE : change le statut ET publie
 * CampagneMiseEnPause.
 * Toute mise en pause ou archivage doit passer ici, sinon affiliate ne
 * désactive pas les participations.
 */
@Component
public class CampaignLifecycle {


    private final ApplicationEventPublisher events;
    private final OfferMetrics metrics;

    public CampaignLifecycle(ApplicationEventPublisher events, OfferMetrics metrics) {
        this.events = events;
        this.metrics = metrics;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void pause(Campaign campaign, Motif motif) {
        campaign.pause();
        publish(campaign, motif);
        metrics.pause(motif); // ne compte que BUDGET_EPUISE et SUSPENSION_ADVERTISER
    }

    /**
     * → ENDED (archivage) puis publication. Lève InvalidStatusTransitionException
     * (sans rien publier) sinon.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void end(Campaign campaign, Motif motif) {
        campaign.end();
        publish(campaign, motif);
    }

    private void publish(Campaign campaign, Motif motif) {
        events.publishEvent(new CampagneMiseEnPause(campaign.getId(), campaign.getStatus().name(), motif));
    }
}