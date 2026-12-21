package com.affiliateLink.offer.internal.listener;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import com.affiliateLink.offer.CampagneMiseEnPause.Motif;
import com.affiliateLink.offer.internal.entity.Campaign;
import com.affiliateLink.offer.internal.entity.CampaignStatus;
import com.affiliateLink.offer.internal.repository.CampaignRepository;
import com.affiliateLink.offer.internal.service.CampaignLifecycle;
import com.affiliateLink.profile.ProfileSuspended;

@Component
class ProfileSuspendedListener {

    private static final Logger log = LoggerFactory.getLogger(ProfileSuspendedListener.class);
    private final CampaignRepository campaignRepository;
    private final CampaignLifecycle campaignLifecycle;

    ProfileSuspendedListener(CampaignRepository campaignRepository, CampaignLifecycle campaignLifecycle) {
        this.campaignRepository = campaignRepository;
        this.campaignLifecycle = campaignLifecycle;
    }

    // Après le COMMIT de la suspension, dans un autre thread et sa propre
    // transaction (REQUIRES_NEW).
    @ApplicationModuleListener
    void on(ProfileSuspended event) {
        List<Campaign> active = campaignRepository /*
                                                    * hna kan go lih sir dir select offer o compaign dyale had
                                                    * advertiser li status dyale active
                                                    */
                .findByOfferAdvertiserIdAndStatus(event.profileId(), CampaignStatus.ACTIVE);
                                    // f metrix: offerMetrics.pause(motif)
        active.forEach(campaign -> campaignLifecycle.pause(campaign, Motif.SUSPENSION_ADVERTISER));// hna katgolih dez
                                                                                                   // 3la kela compaign
                                                                                                   // o dir liha pause
        // log.info("Advertiser {} suspended: {} campaign(s) paused", event.profileId(), active.size());
        log.atInfo()
                .setMessage("Advertiser {} suspended: {} campaign(s) paused")
                .addArgument(event.profileId())
                .addArgument(active.size())
                .addKeyValue("event", "campagne.pause")
                .addKeyValue("cause", "advertiser_suspendu")
                .addKeyValue("advertiserId", event.profileId())
                .addKeyValue("campagnesPausees", active.size())
                .log();
    }
}
