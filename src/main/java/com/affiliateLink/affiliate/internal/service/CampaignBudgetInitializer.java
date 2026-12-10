package com.affiliateLink.affiliate.internal.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.affiliate.internal.repository.CampaignBudgetRepository;
import com.affiliateLink.offer.CampaignInfo;

/**
 * Crée la ligne affiliate_campaign_budgets d'une campagne à sa première
 * commission,
 * avec le budget lu depuis l'API publique d'offer.
 */
@Component
public class CampaignBudgetInitializer {

    private static final Logger log = LoggerFactory.getLogger(CampaignBudgetInitializer.class);

    private final CampaignBudgetRepository campaignBudgetRepository;

    public CampaignBudgetInitializer(CampaignBudgetRepository campaignBudgetRepository) {
        this.campaignBudgetRepository = campaignBudgetRepository;
    }

    /**
     * Toujours dans la transaction de la commission : la ligne sera verrouillée
     * juste après.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void ensureExists(CampaignInfo campaign) {// CampingInfo params l commission sevice(CPC فـClickService ولا
                                                     // CPA فـPostbackService) car commision à des CampaignInfo donc pas
                                                     // de le demander par OfferApi
        if (campaignBudgetRepository.insertIfAbsent(campaign.id(), campaign.budget()) == 1) {
            log.info("Budget initialisé pour la campagne {}", campaign.id());
        }
    }
}