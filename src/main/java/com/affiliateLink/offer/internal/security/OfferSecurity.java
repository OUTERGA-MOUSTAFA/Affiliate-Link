package com.affiliateLink.offer.internal.security;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.offer.internal.repository.CampaignRepository;
import com.affiliateLink.offer.internal.repository.OfferRepository;
import com.affiliateLink.profile.CurrentProfile;

/**
 * Règles de propriété du module offer, appelées depuis @PreAuthorize :
 * @PreAuthorize("@offerSecurity.isOfferOwner(#id, principal)")
 * chez quelqu'un d'autre.
 */
@Component("offerSecurity")
@Transactional(readOnly = true)
public class OfferSecurity {

    private final OfferRepository offerRepository;
    private final CampaignRepository campaignRepository;

    public OfferSecurity(OfferRepository offerRepository, CampaignRepository campaignRepository) {
        this.offerRepository = offerRepository;
        this.campaignRepository = campaignRepository;
    }

    /**
     * true si l'offre m'appartient, ou si elle n'existe pas : le service répondra
     * alors 404
     * (choix de l'API : 404 = inexistante, 403 = appartient à quelqu'un d'autre).
     */
    public boolean isOfferOwner(Long offerId, CurrentProfile current) {
        if (offerId == null || current == null) {
            return false; // fail closed
        }
        return !offerRepository.existsById(offerId)
                || offerRepository.existsByIdAndAdvertiserId(offerId, current.id());
    }

    public boolean isCampaignOwner(Long campaignId, CurrentProfile current) {
        if (campaignId == null || current == null) {
            return false;
        }
        return !campaignRepository.existsById(campaignId)
                || campaignRepository.existsByIdAndOfferAdvertiserId(campaignId, current.id());
    }
}