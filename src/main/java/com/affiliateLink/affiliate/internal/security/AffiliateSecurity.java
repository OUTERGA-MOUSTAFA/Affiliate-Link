package com.affiliateLink.affiliate.internal.security;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.affiliate.internal.repository.CommissionRepository;
import com.affiliateLink.affiliate.internal.repository.ParticipationRepository;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.profile.CurrentProfile;

/**
 * Règles de propriété du module affiliate, appelées depuis @PreAuthorize :
 * {@code @PreAuthorize("hasRole('ADVERTISER') and @affiliateSecurity.isCommissionOwner(#id, principal)")}
 */
@Component("affiliateSecurity")
@Transactional(readOnly = true)
public class AffiliateSecurity {

    private final CommissionRepository commissionRepository;
    private final ParticipationRepository participationRepository;
    private final OfferApi offerApi;

    public AffiliateSecurity(CommissionRepository commissionRepository,
            ParticipationRepository participationRepository, OfferApi offerApi) {
        this.commissionRepository = commissionRepository;
        this.participationRepository = participationRepository;
        this.offerApi = offerApi;
    }

    /**
     * true si la commission appartient à une campagne de cet advertiser, ou si elle
     * n'existe pas :
     * le service répondra alors 404 (choix de l'API : 404 = inexistante, 403 = à
     * quelqu'un d'autre).
     * Données incohérentes (participation ou campagne introuvable) : false, par
     * prudence.
     */
    public boolean isCommissionOwner(Long commissionId, CurrentProfile current) {
        if (commissionId == null || current == null) {
            return false; // fail closed
        }
        return commissionRepository.findById(commissionId)
                .map(commission -> participationRepository.findById(commission.getParticipationId())
                        .flatMap(participation -> offerApi.getCampaign(participation.getCampaignId()))
                        .map(campaign -> current.id().equals(campaign.advertiserId()))
                        .orElse(false)) // participation ou campagne introuvable : refus
                .orElse(true); // commission inexistante : le service répondra 404
    }
    
    // true si la campagne appartient à cet advertiser, ou si elle n'existe pas (le
    // service répondra 404), comme isCommissionOwner. Passe par OfferApi : jamais
    // par un bean interne d'offer.

    public boolean isCampaignOwner(Long campaignId, CurrentProfile current) {
        if (campaignId == null || current == null) {
            return false; // fail closed
        }
        return offerApi.getCampaign(campaignId)
                .map(campaign -> current.id().equals(campaign.advertiserId()))
                .orElse(true);
    }
}