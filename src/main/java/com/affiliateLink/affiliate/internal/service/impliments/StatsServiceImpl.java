package com.affiliateLink.affiliate.internal.service.impliments;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.affiliateLink.affiliate.internal.dto.CampaignStats;
import com.affiliateLink.affiliate.internal.dto.ParticipationStats;
import com.affiliateLink.affiliate.internal.dto.PublisherCommission;
import com.affiliateLink.affiliate.internal.repository.CampaignStatsRow;
import com.affiliateLink.affiliate.internal.repository.CommissionRepository;
import com.affiliateLink.affiliate.internal.repository.ParticipationStatsRow;
import com.affiliateLink.affiliate.internal.repository.StatsRepository;
import com.affiliateLink.affiliate.internal.service.StatsService;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.CampaignInfo;
import com.affiliateLink.offer.OfferApi;

@Service
@Transactional(readOnly = true)
public class StatsServiceImpl implements StatsService {

    private final StatsRepository statsRepository;
    private final OfferApi offerApi;
    private final int maxPageSize;
    private final CommissionRepository commissionRepository;

    public StatsServiceImpl(StatsRepository statsRepository, CommissionRepository commissionRepository,
            OfferApi offerApi, @Value("${spring.data.web.pageable.max-page-size:100}") int maxPageSize) {
        this.statsRepository = statsRepository;
        this.commissionRepository = commissionRepository;
        this.offerApi = offerApi;
        this.maxPageSize = maxPageSize;
    }

    @Override
    public Page<ParticipationStats> forPublisher(Long publisherId, Pageable pageable) {
        return statsRepository.participationStats(publisherId, capped(pageable))
                .map(ParticipationStatsRow::toStats);
    }

    @Override
    public Page<CampaignStats> forAdvertiser(Long advertiserId, Pageable pageable) {
        // 1. Les campagnes de l'advertiser, filtrées et paginées par offer
        Page<CampaignInfo> campaigns = offerApi.campaignsOf(advertiserId, capped(pageable));
        if (campaigns.isEmpty()) {
            return campaigns.map(this::withoutActivity); // jamais de « IN () » en SQL
        }

        // 2. Les indicateurs de ces seules campagnes, en une requête
        List<Long> ids = campaigns.map(CampaignInfo::id).getContent();
        Map<Long, CampaignStatsRow> rows = statsRepository.campaignStats(ids).stream()
                .collect(Collectors.toMap(CampaignStatsRow::getCampaignId, Function.identity()));

        // 3. Dans l'ordre de la page ; une campagne sans participation apparaît avec
        // des zéros
        return campaigns.map(campaign -> {
            CampaignStatsRow row = rows.get(campaign.id());
            return (row != null) ? row.toStats(campaign.budget()) : withoutActivity(campaign);
        });
    }

    // Taille plafonnée, tri ignoré : l'ordre est fixé dans les requêtes (pagination
    // stable).
    private Pageable capped(Pageable pageable) {
        if (pageable == null || pageable.isUnpaged()) {
            return PageRequest.of(0, maxPageSize); // jamais « tout » : une page de taille maximale
        }
        return PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), maxPageSize));
    }

    private CampaignStats withoutActivity(CampaignInfo campaign) {
        return new CampaignStats(campaign.id(), 0, 0, 0, null, null, campaign.budget());
    }

    @Override
    public Page<PublisherCommission> commissionsOf(Long publisherId, Pageable pageable) {
        return commissionRepository.commissionsOfPublisher(publisherId, capped(pageable));
    }

    @Override
    public CampaignStats forCampaign(Long campaignId) {
        CampaignInfo campaign = offerApi.getCampaign(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne introuvable"));
        return statsRepository.campaignStats(List.of(campaignId)).stream()
                .findFirst()
                .map(row -> row.toStats(campaign.budget()))
                .orElseGet(() -> withoutActivity(campaign)); // aucune participation : des zéros
    }
}