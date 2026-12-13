package com.affiliateLink.affiliate.internal.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.affiliateLink.affiliate.internal.dto.CampaignStats;
import com.affiliateLink.affiliate.internal.dto.ParticipationStats;

/**
 * Tableaux de bord (US6). Les identifiants viennent toujours du token.
 * Taille de page plafonnée (spring.data.web.pageable.max-page-size), tri imposé par le serveur.
 */
public interface StatsService {

    /** Une ligne par participation du publisher (scénario 6.1.1). */
    Page<ParticipationStats> forPublisher(Long publisherId, Pageable pageable);

    /** Une ligne par campagne de l'advertiser, même sans activité (scénario 6.1.2). */
    Page<CampaignStats> forAdvertiser(Long advertiserId, Pageable pageable);
}