package com.affiliateLink.affiliate.internal.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.affiliateLink.affiliate.internal.dto.CampaignStats;
import com.affiliateLink.affiliate.internal.dto.ParticipationStats;
import com.affiliateLink.affiliate.internal.dto.PublisherCommission;

/**
 * Tableaux de bord (US6). Les identifiants viennent toujours du token.
 * Taille de page plafonnée (spring.data.web.pageable.max-page-size), tri imposé
 * par le serveur.
 */
public interface StatsService {

    // Une ligne par participation du publisher
    Page<ParticipationStats> forPublisher(Long publisherId, Pageable pageable);

    // Une ligne par campagne de l'advertiser, même sans activité/
    Page<CampaignStats> forAdvertiser(Long advertiserId, Pageable pageable);

    // Commissions du publisher, refusées comprises avec leur motif
    Page<PublisherCommission> commissionsOf(Long publisherId, Pageable pageable);

    // Indicateurs d'une seule campagne ; la propriété est vérifiée avant (@PreAuthorize).
    CampaignStats forCampaign(Long campaignId);
}