package com.affiliateLink.offer.internal.security;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.offer.internal.repository.CampaignRepository;
import com.affiliateLink.offer.internal.repository.OfferRepository;
import com.affiliateLink.profile.CurrentProfile;

/**
 * Règles de propriété du module offer, appelées depuis @PreAuthorize :
 * @PreAuthorize("@offerSecurity.isOfferOwner(#id, principal)")
 * Une ressource inexistante renvoie false : on ne révèle pas si un id existe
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

    public boolean isOfferOwner(Long offerId, CurrentProfile current) {
        if (offerId == null || current == null) {
            return false;
        }
        return offerRepository.existsByIdAndAdvertiserId(offerId, current.id());
    }

    public boolean isCampaignOwner(Long campaignId, CurrentProfile current) {
        if (campaignId == null || current == null) {
            return false;
        }
        return campaignRepository.existsByIdAndOfferAdvertiserId(campaignId, current.id());
    }
}