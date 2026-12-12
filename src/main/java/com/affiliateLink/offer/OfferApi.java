package com.affiliateLink.offer;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
public interface OfferApi {
    // getCampaign(id)
    Optional<CampaignInfo> getCampaign(Long campaignId);

    /**
     * Campagnes de cet advertiser, filtrées en SQL, paginées (tableau de bord,
     * US6).
     */
    Page<CampaignInfo> campaignsOf(Long advertiserId, Pageable pageable);
}
