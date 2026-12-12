package com.affiliateLink.offer.internal.service.impliments;

import java.util.Optional;
import org.springframework.stereotype.Service;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;
import com.affiliateLink.offer.internal.entity.Campaign;
import com.affiliateLink.offer.internal.repository.CampaignRepository;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Page;
import  org.springframework.data.domain.Pageable;
@Service
@Transactional(readOnly = true)
public class OfferApiImpl implements OfferApi {

    private final CampaignRepository campaignRepository;

    public OfferApiImpl(CampaignRepository campaignRepository) {
        this.campaignRepository = campaignRepository;
    }

    @Override
    public Optional<CampaignInfo> getCampaign(Long campaignId) {
        return campaignRepository.findById(campaignId).map(OfferApiImpl::toInfo);
    }

    @Override
    public Page<CampaignInfo> campaignsOf(Long advertiserId, Pageable pageable) {
        return campaignRepository.findByOfferAdvertiserId(advertiserId, pageable).map(OfferApiImpl::toInfo);
    }

    /** L'offre est LAZY : appelé dans la transaction (readOnly) de la classe. */
    private static CampaignInfo toInfo(Campaign campaign) {
        return new CampaignInfo(campaign.getId(),
                campaign.getOffer().getId(),
                campaign.getOffer().getAdvertiserId(),
                campaign.getName(),
                campaign.getStartDate(),
                campaign.getEndDate(),
                campaign.getBudget(),
                campaign.getPayoutModel().name(),
                campaign.getPayoutValue(),
                campaign.getStatus().name(),
                campaign.getOffer().getLandingUrl());
    }
}