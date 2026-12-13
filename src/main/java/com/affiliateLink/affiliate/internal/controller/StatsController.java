package com.affiliateLink.affiliate.internal.controller;

import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.affiliateLink.affiliate.internal.dto.CampaignStats;
import com.affiliateLink.affiliate.internal.dto.ParticipationStats;
import com.affiliateLink.affiliate.internal.dto.PublisherCommission;
import com.affiliateLink.affiliate.internal.service.StatsService;
import com.affiliateLink.common.PageResponse;
import com.affiliateLink.profile.CurrentProfile;

/**
 * Tableaux de bord (US6). Les listes « me » prennent l'identifiant dans le token, jamais dans l'URL :
 * chacun ne voit que ses propres données. Paramètres : ?page=0&size=20 (size plafonnée à 100, tri ignoré).
 */
@RestController
@RequestMapping("/api")
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    /** Scénario 6.1.1 : une ligne par participation du publisher. */
    @GetMapping("/publishers/me/stats")
    @PreAuthorize("hasRole('PUBLISHER')")
    public PageResponse<ParticipationStats> myStats(@AuthenticationPrincipal CurrentProfile current,
            Pageable pageable) {
        return PageResponse.from(statsService.forPublisher(current.id(), pageable));
    }

    /** Scénario 6.1.1 : ses commissions, la refusée avec son motif. */
    @GetMapping("/publishers/me/commissions")
    @PreAuthorize("hasRole('PUBLISHER')")
    public PageResponse<PublisherCommission> myCommissions(@AuthenticationPrincipal CurrentProfile current,
            Pageable pageable) {
        return PageResponse.from(statsService.commissionsOf(current.id(), pageable));
    }

    /** Scénario 6.1.2 : une ligne par campagne de l'advertiser. */
    @GetMapping("/advertisers/me/campaigns/stats")
    @PreAuthorize("hasRole('ADVERTISER')")
    public PageResponse<CampaignStats> myCampaignsStats(@AuthenticationPrincipal CurrentProfile current,
            Pageable pageable) {
        return PageResponse.from(statsService.forAdvertiser(current.id(), pageable));
    }

    /** Détail d'une campagne : seul son advertiser (6.1.3 : 403 pour les autres, 404 si inexistante). */
    @GetMapping("/advertisers/me/campaigns/{campaignId}/stats")
    @PreAuthorize("hasRole('ADVERTISER') and @affiliateSecurity.isCampaignOwner(#campaignId, principal)")
    public CampaignStats campaignStats(@PathVariable Long campaignId) {
        return statsService.forCampaign(campaignId);
    }
}