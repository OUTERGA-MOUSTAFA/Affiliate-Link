package com.affiliateLink.offer.internal.listener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import com.affiliateLink.common.BudgetEpuise;
import com.affiliateLink.offer.CampagneMiseEnPause.Motif;
import com.affiliateLink.offer.internal.entity.CampaignStatus;
import com.affiliateLink.offer.internal.repository.CampaignRepository;
import com.affiliateLink.offer.internal.service.CampaignLifecycle;

/**
 * US8 : le budget d'une campagne est épuisé côté affiliate → la campagne passe
 * en pause.
 * Idempotent : l'événement peut être rejoué (republication au redémarrage) et
 * la campagne peut déjà
 * être en pause ou terminée ; seule une campagne ACTIVE change, sinon rien (pas
 * d'exception, sinon la
 * publication resterait incomplète et serait rejouée en échec à chaque
 * démarrage).
 */
@Component
class BudgetEpuiseListener {

    private static final Logger log = LoggerFactory.getLogger(BudgetEpuiseListener.class);

    private final CampaignRepository campaignRepository;
    private final CampaignLifecycle campaignLifecycle;

    
    BudgetEpuiseListener(CampaignRepository campaignRepository, CampaignLifecycle campaignLifecycle) {
        this.campaignRepository = campaignRepository;
        this.campaignLifecycle = campaignLifecycle;
    }

    @ApplicationModuleListener
    void on(BudgetEpuise event) {
        campaignRepository.findById(event.campaignId()).ifPresentOrElse(
                campaign -> {
                    if (campaign.getStatus() == CampaignStatus.ACTIVE) {
                        // f metrix offerMetrics.pause(motif)
                        campaignLifecycle.pause(campaign, Motif.BUDGET_EPUISE); // statut + CampagneMiseEnPause //
                                                                                // UPDATE au COMMIT (transaction
                                                                                // REQUIRES_NEW du listener)
                        // log.info("Campagne {} mise en pause : budget épuisé", campaign.getId());
                        log.atInfo()
                                .setMessage("Campagne {} mise en pause : budget épuisé")
                                .addArgument(campaign.getId())
                                .addKeyValue("event", "campagne.pause")
                                .addKeyValue("cause", "budget_epuise")
                                .addKeyValue("campaignId", campaign.getId())
                                .log();
                    } else {
                        // log.info("Budget épuisé pour la campagne {} déjà {} : rien à faire",
                        //         campaign.getId(), campaign.getStatus());
                        log.atInfo()
                                .setMessage("Budget épuisé pour la campagne {} déjà {} : rien à faire")
                                .addArgument(campaign.getId())
                                .addArgument(campaign.getStatus())
                                .addKeyValue("event", "campagne.pause_ignoree")
                                .addKeyValue("campaignId", campaign.getId())
                                .addKeyValue("statut", campaign.getStatus())
                                .log();
                    }
                },
                // () -> log.warn("Budget épuisé pour une campagne inconnue {}", event.campaignId()));
                () -> log.atWarn()
                        .setMessage("Budget épuisé pour une campagne inconnue {}")
                        .addArgument(event.campaignId())
                        .addKeyValue("event", "campagne.inconnue")
                        .addKeyValue("campaignId", event.campaignId())
                        .log());
    }
}