package com.affiliateLink.offer.internal.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.offer.CampagneMiseEnPause;
import com.affiliateLink.offer.CampagneMiseEnPause.Motif;
import com.affiliateLink.offer.internal.entity.Campaign;

/**
 * Seul point de sortie de l'état ACTIVE : change le statut ET publie CampagneMiseEnPause.
 * Toute mise en pause ou archivage doit passer ici, sinon affiliate ne désactive pas les participations.
 */
@Component
public class CampaignLifecycle {

    private final ApplicationEventPublisher events;

    public CampaignLifecycle(ApplicationEventPublisher events) {
        this.events = events;
    }

    /** ACTIVE → PAUSED puis publication. Lève InvalidStatusTransitionException (sans rien publier) sinon. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void pause(Campaign campaign, Motif motif) {
        campaign.pause();
        publish(campaign, motif);
    }

    /** → ENDED (archivage) puis publication. Lève InvalidStatusTransitionException (sans rien publier) sinon. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void end(Campaign campaign, Motif motif) {
        campaign.end();
        publish(campaign, motif);
    }

    private void publish(Campaign campaign, Motif motif) {
        events.publishEvent(new CampagneMiseEnPause(campaign.getId(), campaign.getStatus().name(), motif));
    }
}