package com.affiliateLink.affiliate.internal.listener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import com.affiliateLink.affiliate.internal.repository.ParticipationRepository;
import com.affiliateLink.offer.CampagneMiseEnPause;

/**
 * US8 : une campagne mise en pause ou archivée par offer désactive toutes ses participations ;
 * ses liens /r/{code} répondent alors 404. Les clics et commissions passés restent intacts.
 */
@Component
class CampagneMiseEnPauseListener {

    private static final Logger log = LoggerFactory.getLogger(CampagneMiseEnPauseListener.class);

    private final ParticipationRepository participationRepository;

    CampagneMiseEnPauseListener(ParticipationRepository participationRepository) {
        this.participationRepository = participationRepository;
    }

    @ApplicationModuleListener
    void on(CampagneMiseEnPause event) {
        int deactivated = participationRepository.deactivateAllByCampaignId(event.campaignId());
        // log.info("Campagne {} {} ({}) : {} participation(s) désactivée(s)",
        //         event.campaignId(), event.status(), event.motif(), deactivated);
        log.atInfo()
                .setMessage("Campagne {} {} ({}) : {} participation(s) désactivée(s)")
                .addArgument(event.campaignId())
                .addArgument(event.status())
                .addArgument(event.motif())
                .addArgument(deactivated)
                .addKeyValue("event", "participations.desactivees")
                .addKeyValue("campaignId", event.campaignId())
                .addKeyValue("statut", event.status())
                .addKeyValue("motif", event.motif())
                .addKeyValue("participationsDesactivees", deactivated)
                .log();
    }
}